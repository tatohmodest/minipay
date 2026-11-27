package com.minipay.momo;

import com.minipay.domain.Account;
import com.minipay.domain.AccountType;
import com.minipay.domain.Channel;
import com.minipay.domain.Transaction;
import com.minipay.domain.TransactionType;
import com.minipay.exception.ConflictException;
import com.minipay.exception.IdempotencyConflictException;
import com.minipay.exception.NotFoundException;
import com.minipay.momo.MomoPayment.Kind;
import com.minipay.momo.PayUnitGateway.Outcome;
import com.minipay.momo.PayUnitGateway.Reply;
import com.minipay.repository.AccountRepository;
import com.minipay.service.AccountService;
import com.minipay.service.LedgerService;
import com.minipay.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Real mobile money through PayUnit, written as a saga: a chain of local steps where each step that
 * can go wrong has a compensation.
 *
 * <p><b>Deposit (collection):</b> save PENDING -> PayUnit sends the "approve" prompt to the phone ->
 * the customer approves -> PayUnit says SUCCESS -> only now the wallet is credited (minus the fee).
 * Nothing is credited on a promise: a webhook only tells us WHICH payment to check, and we ask PayUnit
 * for the real status before moving any money.
 *
 * <p><b>Withdrawal / send to a number (payout):</b> save PENDING -> take amount + fee from the wallet
 * (so it can't be spent twice) -> PayUnit creates and confirms the payout. If PayUnit definitely refuses,
 * the compensation runs: a REFUND gives the money and the fee back. If the answer is unclear (timeout),
 * we keep it PENDING and check again later, because refunding a payout that actually went out would pay
 * the person twice.
 */
@Service
public class MomoService {

    private static final Logger log = LoggerFactory.getLogger(MomoService.class);

    /** A collection nobody approved is given up after this long. */
    static final Duration COLLECTION_EXPIRY = Duration.ofMinutes(30);
    /** The same payout (number + amount) can't be started twice within this window, whatever the key. */
    static final Duration REPEAT_PAYOUT_WINDOW = Duration.ofSeconds(60);
    /** A second prompt for the same number + amount isn't sent while the first may still be on the phone. */
    static final Duration REPEAT_COLLECTION_WINDOW = Duration.ofMinutes(2);
    /** Don't ask PayUnit about the same payment more than once in this window (the app polls every few seconds). */
    private static final Duration MIN_CHECK_INTERVAL = Duration.ofSeconds(4);

    private final PayUnitGateway payunit;
    private final MomoPaymentRepository repo;
    private final PaymentService payments;
    private final LedgerService ledger;
    private final AccountService accountService;
    private final AccountRepository accounts;
    private final TransactionTemplate tx;

    public MomoService(PayUnitGateway payunit, MomoPaymentRepository repo, PaymentService payments,
                       LedgerService ledger, AccountService accountService, AccountRepository accounts,
                       TransactionTemplate tx) {
        this.payunit = payunit;
        this.repo = repo;
        this.payments = payments;
        this.ledger = ledger;
        this.accountService = accountService;
        this.accounts = accounts;
        this.tx = tx;
    }

    // ------------------------------------------------------------------ deposit

    public MomoPayment startCollection(UUID userId, UUID accountId, String key, BigDecimal amount, String currency,
                                       Channel channel, String msisdn) {
        var existing = repo.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return sameRequest(existing.get(), key, Kind.COLLECTION, amount, msisdn);   // retry: no second prompt
        }
        MomoPayment fresh = new MomoPayment(Kind.COLLECTION, userId, accountId, amount, currency, channel, msisdn,
                null, key);
        MomoPayment p = create(fresh);
        if (!p.getId().equals(fresh.getId())) {
            return p;                       // lost a race with an identical request: that one sends the prompt
        }
        try {
            Reply r = payunit.collect(p.getReference(), amount, currency, CameroonPhone.gateway(channel), msisdn);
            return apply(p.getId(), r.outcome(), r.outcome() == Outcome.FAILED
                    ? friendly(r.message(), "The payment could not start. Nothing was taken.")
                    : "Approve the payment on your phone (dial *126# for MTN or #150*50# for Orange if no prompt appears).");
        } catch (PayUnitException e) {
            if (e.unclear()) {
                return note(p.getId(), "Waiting for the mobile money provider. Check your phone to approve.");
            }
            return apply(p.getId(), Outcome.FAILED, friendly(e.getMessage(), "The payment could not start. Nothing was taken."));
        }
    }

    // ------------------------------------------------------------------ withdrawal / send to a number

    public MomoPayment startPayout(UUID userId, UUID accountId, String key, BigDecimal amount, String currency,
                                   Channel channel, String msisdn, String beneficiaryName, String reference) {
        var existing = repo.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return sameRequest(existing.get(), key, Kind.PAYOUT, amount, msisdn);       // retry: never pays twice
        }
        MomoPayment fresh = new MomoPayment(Kind.PAYOUT, userId, accountId, amount, currency, channel, msisdn,
                beneficiaryName, key);
        MomoPayment p = create(fresh);
        if (!p.getId().equals(fresh.getId())) {
            return p;                       // lost a race with an identical request
        }

        // Step 1: reserve the money. Insufficient funds etc. stop everything here, before PayUnit is called.
        try {
            PaymentService.Result debit = payments.withdraw(key, accountId, amount, reference);
            Transaction t = debit.transaction();
            tx.executeWithoutResult(s -> repo.findByIdForUpdate(p.getId()).ifPresent(row -> row.attachLedger(t.getId(), t.getFee())));
        } catch (RuntimeException e) {
            // Nothing was taken (e.g. not enough money): forget this attempt so the user can correct and retry.
            if (payments.findByKey(key).isEmpty()) {
                tx.executeWithoutResult(s -> repo.deleteById(p.getId()));
            }
            throw e;
        }

        // Step 2: ask PayUnit to send it.
        String gateway = CameroonPhone.gateway(channel);
        String name = clean(beneficiaryName, "MiniPay user", 60);
        String note = clean(reference, "MiniPay withdrawal", 80);
        Reply created;
        try {
            created = payunit.createPayout(p.getReference(), amount, currency, gateway, "237" + msisdn, name);
        } catch (PayUnitException e) {
            if (e.unclear()) {
                return note(p.getId(), "Your money is on its way. This usually takes less than two minutes.");
            }
            return apply(p.getId(), Outcome.FAILED, friendly(e.getMessage(), "The transfer could not start."));
        }
        if (created.outcome() == Outcome.FAILED || created.payToken() == null) {
            return apply(p.getId(), Outcome.FAILED, friendly(created.message(), "The transfer could not start."));
        }
        tx.executeWithoutResult(s -> repo.findByIdForUpdate(p.getId()).ifPresent(row -> row.attachPayToken(created.payToken())));

        try {
            Reply confirmed = payunit.confirmPayout(created.payToken(), note);
            if (confirmed.outcome() == Outcome.FAILED) {
                // Only believe "failed" if PayUnit's own status lookup agrees; otherwise keep checking.
                Reply check = safeStatus(p.getKind(), created.payToken());
                Outcome o = check != null && check.outcome() != Outcome.PENDING ? check.outcome() : Outcome.PENDING;
                return apply(p.getId(), o, friendly(confirmed.message(), "The transfer was refused."));
            }
            return apply(p.getId(), confirmed.outcome(), "Your money is on its way. This usually takes less than two minutes.");
        } catch (PayUnitException e) {
            // Created but confirm unclear or refused: we can't be sure it didn't go out. Never refund blindly.
            log.warn("PayUnit confirm for {} not clear, keeping it pending: {}", p.getReference(), e.getMessage());
            return note(p.getId(), "Your money is on its way. This usually takes less than two minutes.");
        }
    }

    // ------------------------------------------------------------------ checking and settling

    /** The app polls this while it shows "waiting". Asks PayUnit (at most every few seconds) and settles. */
    public MomoPayment refresh(UUID id) {
        MomoPayment p = get(id);
        if (!p.isPending() || p.getUpdatedAt().isAfter(Instant.now().minus(MIN_CHECK_INTERVAL))) {
            return p;
        }
        if (p.getKind() == Kind.PAYOUT && p.getTransactionId() == null) {
            return p;                       // still being set up
        }
        return refreshNow(id);
    }

    /** A PayUnit callback named this payment. Its body is untrusted, so we only use it to know what to check. */
    public void onNotify(String referenceOrToken) {
        if (referenceOrToken == null || referenceOrToken.isBlank()) {
            return;
        }
        repo.findByReference(referenceOrToken)
                .or(() -> repo.findFirstByPayToken(referenceOrToken))
                .filter(MomoPayment::isPending)
                .ifPresent(p -> {
                    try {
                        refreshNow(p.getId());
                    } catch (RuntimeException e) {
                        log.warn("Could not check {} after a PayUnit callback: {}", p.getReference(), e.getMessage());
                    }
                });
    }

    /** Background safety net: checks every payment still pending (missed callbacks, app closed, crashes). */
    public int reconcile() {
        List<MomoPayment> pending = repo.findByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(MomoPayment.Status.PENDING,
                Instant.now().minusSeconds(20), PageRequest.of(0, 100));
        int settled = 0;
        for (MomoPayment p : pending) {
            try {
                if (p.getKind() == Kind.PAYOUT && p.getTransactionId() == null) {
                    recoverHalfStartedPayout(p);
                    continue;
                }
                if (!refreshNow(p.getId()).isPending()) {
                    settled++;
                }
            } catch (RuntimeException e) {
                log.warn("Reconcile of {} failed: {}", p.getReference(), e.getMessage());
            }
        }
        return settled;
    }

    public MomoPayment get(UUID id) {
        return repo.findById(id).orElseThrow(() -> new NotFoundException("Payment", id));
    }

    public List<MomoPayment> recent(UUID userId, int limit) {
        return repo.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, Math.max(1, Math.min(limit, 50))));
    }

    private MomoPayment refreshNow(UUID id) {
        MomoPayment p = get(id);
        String lookup = p.getKind() == Kind.PAYOUT && p.getPayToken() != null ? p.getPayToken() : p.getReference();
        Reply r = safeStatus(p.getKind(), lookup);
        if (r == null) {
            return note(id, p.getMessage());
        }
        if (r.outcome() == Outcome.PENDING && p.getKind() == Kind.COLLECTION
                && p.getCreatedAt().isBefore(Instant.now().minus(COLLECTION_EXPIRY))) {
            return apply(id, Outcome.FAILED, "The payment was not approved in time. Nothing was taken.");
        }
        return apply(id, r.outcome(), r.outcome() == Outcome.FAILED
                ? friendly(r.message(), p.getKind() == Kind.PAYOUT ? "The transfer failed." : "The payment was not completed.")
                : p.getMessage());
    }

    /**
     * The only place a payment's final state is decided. Runs under a row lock, and only moves a
     * PENDING payment, so a webhook, the app's poll and the background check can't settle it twice.
     */
    MomoPayment apply(UUID id, Outcome outcome, String message) {
        return tx.execute(s -> {
            MomoPayment p = repo.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Payment", id));
            if (!p.isPending()) {
                return p;
            }
            switch (outcome) {
                case PENDING -> p.note(message);
                case SUCCESS -> {
                    if (p.getKind() == Kind.COLLECTION) {
                        // Derived idempotency key: even if this ran twice, the wallet is credited once.
                        Transaction t = payments.deposit("momo:" + p.getId(), p.getAccountId(), p.getAmount(),
                                p.getChannel().label() + " · " + mask(p.getPhone())).transaction();
                        p.attachLedger(t.getId(), t.getFee());
                    }
                    p.note(null);
                    p.succeed();
                }
                case FAILED -> p.fail(message, p.getKind() == Kind.PAYOUT ? refund(p) : null);
            }
            return p;
        });
    }

    /** Compensation for a failed payout: give back the amount (from settlement) and the fee (from revenue). */
    private UUID refund(MomoPayment p) {
        if (p.getTransactionId() == null) {
            return null;                    // the wallet was never debited
        }
        String hash = sha256("REFUND|" + p.getId());
        Account settlement = accountService.getSettlementAccount(p.getCurrency());
        Transaction back = ledger.move(TransactionType.REFUND, settlement.getId(), p.getAccountId(), p.getAmount(),
                p.getCurrency(), "momo-refund:" + p.getId(), hash, "Refund · transfer to " + mask(p.getPhone()) + " failed");
        if (p.getFee().signum() > 0) {
            UUID revenue = accounts.findFirstByTypeAndCurrency(AccountType.REVENUE, p.getCurrency())
                    .orElseThrow(() -> new NotFoundException("Revenue account", p.getCurrency())).getId();
            Transaction feeBack = ledger.move(TransactionType.REFUND, revenue, p.getAccountId(), p.getFee(),
                    p.getCurrency(), "momo-refund-fee:" + p.getId(), hash, "Fee refund");
            feeBack.linkTo(back.getId());
        }
        return back.getId();
    }

    /** A payout row saved but the app died before the debit was linked: link it, or close it if nothing was taken. */
    private void recoverHalfStartedPayout(MomoPayment p) {
        if (p.getCreatedAt().isAfter(Instant.now().minus(Duration.ofMinutes(5)))) {
            return;
        }
        var debit = payments.findByKey(p.getIdempotencyKey());
        tx.executeWithoutResult(s -> repo.findByIdForUpdate(p.getId()).ifPresent(row -> {
            if (!row.isPending() || row.getTransactionId() != null) {
                return;
            }
            if (debit.isPresent()) {
                // Money was taken but PayUnit was never called: give it back.
                row.attachLedger(debit.get().getId(), debit.get().getFee());
                row.fail("The transfer could not start. Your money was returned.", refund(row));
            } else {
                row.fail("The transfer could not start. Nothing was taken.", null);
            }
        }));
    }

    private Reply safeStatus(Kind kind, String lookup) {
        try {
            return kind == Kind.COLLECTION ? payunit.collectionStatus(lookup) : payunit.payoutStatus(lookup);
        } catch (PayUnitException e) {
            log.debug("Status check for {} not available yet: {}", lookup, e.getMessage());
            return null;
        }
    }

    /**
     * Saves a new payment, at most one start per wallet at a time: the wallet row is locked
     * (SELECT ... FOR UPDATE) while we look for an identical recent payment and insert this one. So even
     * if three taps arrive at the same moment with different keys, they run one after another and the
     * second and third see the first and are refused. Same key = a retry, answered with the first payment.
     */
    private MomoPayment create(MomoPayment p) {
        try {
            return tx.execute(s -> {
                accounts.findByIdForUpdate(p.getAccountId());
                boolean payout = p.getKind() == Kind.PAYOUT;
                Instant since = Instant.now().minus(payout ? REPEAT_PAYOUT_WINDOW : REPEAT_COLLECTION_WINDOW);
                var statuses = payout ? List.of(MomoPayment.Status.PENDING, MomoPayment.Status.SUCCESS)
                        : List.of(MomoPayment.Status.PENDING);
                var twins = repo.findByUserIdAndKindAndPhoneAndAmountAndCreatedAtAfterAndStatusIn(p.getUserId(),
                        p.getKind(), p.getPhone(), p.getAmount(), since, statuses);
                if (!twins.isEmpty()) {
                    String amount = p.getAmount().setScale(0, java.math.RoundingMode.HALF_UP).toPlainString();
                    throw new ConflictException(payout
                            ? "You just sent " + amount + " " + p.getCurrency() + " to " + mask(p.getPhone())
                              + ". To send the same amount again, wait a minute."
                            : "A payment prompt for " + amount + " " + p.getCurrency()
                              + " is already waiting on your phone. Approve it, or try again in 2 minutes.");
                }
                return repo.saveAndFlush(p);
            });
        } catch (DataIntegrityViolationException e) {
            return repo.findByIdempotencyKey(p.getIdempotencyKey()).orElseThrow(() -> e);
        }
    }

    /** A reused key must carry the same request; otherwise it's a client bug, not a retry. */
    private static MomoPayment sameRequest(MomoPayment p, String key, Kind kind, BigDecimal amount, String msisdn) {
        if (p.getKind() != kind || p.getAmount().compareTo(amount) != 0 || !p.getPhone().equals(msisdn)) {
            throw new IdempotencyConflictException(key.substring(key.indexOf(':') + 1));
        }
        return p;
    }

    private MomoPayment note(UUID id, String message) {
        return tx.execute(s -> {
            MomoPayment p = repo.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Payment", id));
            if (p.isPending()) {
                p.note(message);
            }
            return p;
        });
    }

    /** Customers see a plain sentence, never the provider's raw error text. */
    static String friendly(String providerMessage, String fallback) {
        if (providerMessage == null) {
            return fallback;
        }
        String m = providerMessage.toLowerCase();
        if (m.contains("insufficient") || m.contains("balance")) {
            return "Not enough money in that mobile money account.";
        }
        if (m.contains("invalid") && (m.contains("phone") || m.contains("number") || m.contains("msisdn") || m.contains("account"))) {
            return "That mobile money number is not valid for this network.";
        }
        if (m.contains("cancel") || m.contains("reject") || m.contains("declin")) {
            return "The payment was cancelled on the phone. Nothing was taken.";
        }
        if (m.contains("timeout") || m.contains("expired")) {
            return "The payment was not approved in time. Nothing was taken.";
        }
        return fallback;
    }

    static String mask(String msisdn) {
        return msisdn.length() <= 4 ? msisdn : "•••• " + msisdn.substring(msisdn.length() - 4);
    }

    private static String clean(String raw, String fallback, int max) {
        String s = raw == null ? "" : java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKD)
                .replaceAll("[^\\w\\s.-]", " ").replaceAll("\\s+", " ").trim();
        s = s.isEmpty() ? fallback : s;
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
