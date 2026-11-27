package com.minipay.service;

import com.minipay.domain.Account;
import com.minipay.domain.Transaction;
import com.minipay.domain.TransactionType;
import com.minipay.exception.IdempotencyConflictException;
import com.minipay.exception.InvalidRequestException;
import com.minipay.exception.NotFoundException;
import com.minipay.repository.TransactionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Entry point for moving money. Validates input and makes every call idempotent: if a client
 * retries (network timeout, double click), the same Idempotency-Key returns the original
 * transaction instead of charging twice.
 *
 * Deliberately NOT @Transactional: when LedgerService fails on a duplicate key, its transaction is
 * rolled back, and we need a fresh read here to fetch the winning transaction.
 */
@Service
public class PaymentService {

    private static final int MAX_KEY_LENGTH = 100;

    private final AccountService accountService;
    private final LedgerService ledger;
    private final TransactionRepository transactions;
    private final FeePolicy fees;

    public PaymentService(AccountService accountService, LedgerService ledger, TransactionRepository transactions,
                          FeePolicy fees) {
        this.accountService = accountService;
        this.ledger = ledger;
        this.transactions = transactions;
        this.fees = fees;
    }

    /** The transaction plus whether it was replayed from an earlier request with the same key. */
    public record Result(Transaction transaction, boolean replayed) {
    }

    public Result deposit(String idempotencyKey, UUID accountId, BigDecimal rawAmount, String reference) {
        Account account = accountService.getUserAccount(accountId);
        String currency = account.getCurrency();
        BigDecimal amount = Money.validAmount(rawAmount, currency);
        String hash = hash("DEPOSIT", accountId, Money.canonical(amount), currency, reference);

        // Collection fee: the wallet receives the full amount, then the fee moves from the wallet to revenue.
        BigDecimal fee = fees.collectionFee(amount, currency);
        return idempotent(idempotencyKey, hash, () -> {
            Account settlement = accountService.getSettlementAccount(currency);
            return ledger.moveWithFee(TransactionType.DEPOSIT, settlement.getId(), accountId, amount, fee, accountId,
                    currency, idempotencyKey, hash, reference,
                    "Top-up fee " + fees.collectionPercent().stripTrailingZeros().toPlainString() + "%");
        });
    }

    public Result withdraw(String idempotencyKey, UUID accountId, BigDecimal rawAmount, String reference) {
        Account account = accountService.getUserAccount(accountId);
        String currency = account.getCurrency();
        BigDecimal amount = Money.validAmount(rawAmount, currency);
        String hash = hash("WITHDRAWAL", accountId, Money.canonical(amount), currency, reference);

        // Payout fee: on top of the amount, so the wallet needs amount + fee.
        BigDecimal fee = fees.payoutFee(amount, currency);
        return idempotent(idempotencyKey, hash, () -> {
            Account settlement = accountService.getSettlementAccount(currency);
            return ledger.moveWithFee(TransactionType.WITHDRAWAL, accountId, settlement.getId(), amount, fee, accountId,
                    currency, idempotencyKey, hash, reference,
                    "Cash-out fee " + fees.payoutPercent().stripTrailingZeros().toPlainString() + "%");
        });
    }

    public Result transfer(String idempotencyKey, UUID fromId, UUID toId, BigDecimal rawAmount,
                           String currencyCode, String reference) {
        String currency = Money.normalizeCurrency(currencyCode);
        BigDecimal amount = Money.validAmount(rawAmount, currency);
        // Both ends must be customer accounts; nobody may transfer straight out of a settlement account.
        accountService.getUserAccount(fromId);
        accountService.getUserAccount(toId);
        String hash = hash("TRANSFER", fromId, toId, Money.canonical(amount), currency, reference);

        return idempotent(idempotencyKey, hash,
                () -> ledger.move(TransactionType.TRANSFER, fromId, toId, amount, currency,
                        idempotencyKey, hash, reference));
    }

    /** The transaction created with this idempotency key, if any. */
    public Optional<Transaction> findByKey(String key) {
        return transactions.findByIdempotencyKey(key);
    }

    public Transaction get(UUID id) {
        return transactions.findById(id).orElseThrow(() -> new NotFoundException("Transaction", id));
    }

    private Result idempotent(String key, String hash, Supplier<Transaction> action) {
        validateKey(key);

        // Fast path: we have seen this key before.
        Optional<Transaction> existing = transactions.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return replay(existing.get(), key, hash);
        }

        try {
            return new Result(action.get(), false);
        } catch (DataIntegrityViolationException e) {
            // Race: two requests with the same key arrived together and the other one committed first.
            // Its row is now visible, so answer with it.
            return transactions.findByIdempotencyKey(key)
                    .map(tx -> replay(tx, key, hash))
                    .orElseThrow(() -> e);
        }
    }

    private static Result replay(Transaction tx, String key, String hash) {
        if (!tx.getRequestHash().equals(hash)) {
            throw new IdempotencyConflictException(key);
        }
        return new Result(tx, true);
    }

    private static void validateKey(String key) {
        if (key == null || key.isBlank()) {
            throw new InvalidRequestException("Idempotency-Key header is required");
        }
        if (key.length() > MAX_KEY_LENGTH) {
            throw new InvalidRequestException("Idempotency-Key must be at most " + MAX_KEY_LENGTH + " characters");
        }
    }

    private static String hash(Object... parts) {
        StringBuilder sb = new StringBuilder();
        for (Object part : parts) {
            sb.append(part == null ? "" : part).append('|');
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }
}
