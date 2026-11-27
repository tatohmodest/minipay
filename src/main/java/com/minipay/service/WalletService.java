package com.minipay.service;

import com.minipay.domain.Account;
import com.minipay.domain.Channel;
import com.minipay.domain.EntryDirection;
import com.minipay.domain.LedgerEntry;
import com.minipay.domain.Transaction;
import com.minipay.domain.TransactionType;
import com.minipay.domain.User;
import com.minipay.exception.InvalidRequestException;
import com.minipay.exception.NotFoundException;
import com.minipay.momo.CameroonPhone;
import com.minipay.momo.MomoPayment;
import com.minipay.momo.MomoService;
import com.minipay.momo.PayUnitProperties;
import com.minipay.repository.AccountRepository;
import com.minipay.repository.LedgerEntryRepository;
import com.minipay.repository.TransactionRepository;
import com.minipay.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What a signed-in user can do with their own wallet. Every method takes the user id from the
 * verified session token, never from the request body, so nobody can act on someone else's wallet.
 */
@Service
public class WalletService {

    private static final Pattern CLIENT_KEY = Pattern.compile("^[A-Za-z0-9_-]{8,50}$");

    private final AccountService accountService;
    private final UserService userService;
    private final PaymentService payments;
    private final LedgerEntryRepository entries;
    private final TransactionRepository transactions;
    private final AccountRepository accounts;
    private final UserRepository users;
    private final LimitPolicy limits;
    private final BigDecimal maxAmount;
    private final MomoService momo;
    private final PayUnitProperties payunit;

    public WalletService(AccountService accountService, UserService userService, PaymentService payments,
                         LedgerEntryRepository entries, TransactionRepository transactions,
                         AccountRepository accounts, UserRepository users, LimitPolicy limits,
                         @Value("${minipay.max-transaction-amount}") BigDecimal maxAmount,
                         MomoService momo, PayUnitProperties payunit) {
        this.momo = momo;
        this.payunit = payunit;
        this.limits = limits;
        this.accountService = accountService;
        this.userService = userService;
        this.payments = payments;
        this.entries = entries;
        this.transactions = transactions;
        this.accounts = accounts;
        this.users = users;
        this.maxAmount = maxAmount;
    }

    public record Recipient(UUID userId, String fullName, String maskedPhone, String currency) {
    }

    /**
     * counterpartyHandle is the other person's phone number on transfers (you already exchanged money
     * with them, so you know it); the app uses it for one-tap "Quick send". Null for deposits/withdrawals.
     */
    public record ActivityItem(UUID transactionId, String kind, String direction, BigDecimal amount,
                               String currency, String counterparty, String counterpartyHandle, String note,
                               BigDecimal balanceAfter, Instant createdAt) {
    }

    /** Money in and out over a period, plus the same figures for the period before it (for "+24%"). */
    public record PeriodTotals(BigDecimal in, BigDecimal out, BigDecimal previousIn, BigDecimal previousOut) {
    }

    public record MonthTotals(String month, BigDecimal in, BigDecimal out) {
    }

    public record Stats(String currency, BigDecimal balance, Map<String, PeriodTotals> periods,
                        List<MonthTotals> months) {
    }

    public Account wallet(UUID userId) {
        return accountService.walletOf(userId);
    }

    public PaymentService.Result deposit(UUID userId, String clientKey, BigDecimal amount, Channel channel, String source) {
        requireSimulated();
        requireChannel(channel);
        checkLimit(amount);
        userService.requireActive(userId, true);
        Account wallet = wallet(userId);
        // Simulated provider: in reality we would create a PENDING deposit here, send the customer a
        // mobile-money prompt, and only credit the wallet when the provider's signed webhook confirms.
        return payments.deposit(scopedKey(userId, clientKey), wallet.getId(), amount,
                describe(channel, source));
    }

    public PaymentService.Result withdraw(UUID userId, String clientKey, BigDecimal amount, Channel channel,
                                          String destination, String pin) {
        requireSimulated();
        requireChannel(channel);
        checkLimit(amount);
        userService.requireActive(userId, true);
        Account wallet = wallet(userId);
        limits.checkWithdrawal(amount, wallet.getCurrency());   // before the PIN: no point asking for it
        userService.verifyPin(userId, pin);
        return payments.withdraw(scopedKey(userId, clientKey), wallet.getId(), amount,
                describe(channel, destination));
    }

    public PaymentService.Result send(UUID userId, String clientKey, String recipientIdentifier,
                                      BigDecimal amount, String note, String pin) {
        checkLimit(amount);
        User recipient = findRecipient(recipientIdentifier);
        if (recipient.getId().equals(userId)) {
            throw new InvalidRequestException("You cannot send money to yourself");
        }
        userService.requireActive(userId, true);
        userService.requireActive(recipient.getId(), false);
        Account from = wallet(userId);
        Account to = wallet(recipient.getId());
        String key = scopedKey(userId, clientKey);
        // Double-tap protection on top of the idempotency key: the same amount to the same person
        // within 30 seconds, from a DIFFERENT request, is refused. (A retry with the same key is fine.)
        if (transactions.findByIdempotencyKey(key).isEmpty() && amount != null
                && transactions.existsByTypeAndDebitAccountIdAndCreditAccountIdAndAmountAndCreatedAtAfter(
                TransactionType.TRANSFER, from.getId(), to.getId(), Money.validAmount(amount, from.getCurrency()),
                Instant.now().minusSeconds(30))) {
            throw new com.minipay.exception.ConflictException("You just sent this amount to " + recipient.getFullName()
                    + ". To send it again, wait 30 seconds.");
        }
        userService.verifyPin(userId, pin);
        return payments.transfer(key, from.getId(), to.getId(), amount,
                from.getCurrency(), blankToNull(note));
    }

    /** True when deposits and withdrawals are real mobile money (PayUnit). */
    public boolean liveMobileMoney() {
        return payunit.configured();
    }

    /** Real top-up: PayUnit sends an "approve" prompt to the phone; the wallet is credited once it's paid. */
    public MomoPayment momoDeposit(UUID userId, String clientKey, BigDecimal amount, Channel channel, String phone) {
        requireLive();
        checkLimit(amount);
        userService.requireActive(userId, true);
        Account wallet = wallet(userId);
        requireXaf(wallet);
        BigDecimal value = Money.validAmount(amount, wallet.getCurrency());
        if (value.compareTo(BigDecimal.valueOf(100)) < 0) {
            throw new InvalidRequestException("The minimum top-up is 100 FCFA");
        }
        String msisdn = mobileNumber(phone, channel);
        return momo.startCollection(userId, wallet.getId(), scopedKey(userId, clientKey), value,
                wallet.getCurrency(), channel, msisdn);
    }

    /**
     * Real cash-out: to your own number (withdraw) or to anyone's MTN / Orange number (send).
     * Same limits, fee and PIN as a withdrawal.
     */
    public MomoPayment momoPayout(UUID userId, String clientKey, BigDecimal amount, Channel channel, String phone,
                                  String name, String note, String pin) {
        requireLive();
        checkLimit(amount);
        userService.requireActive(userId, true);
        Account wallet = wallet(userId);
        requireXaf(wallet);
        BigDecimal value = Money.validAmount(amount, wallet.getCurrency());
        String msisdn = mobileNumber(phone, channel);
        limits.checkWithdrawal(value, wallet.getCurrency());
        userService.verifyPin(userId, pin);
        User me = userService.get(userId);
        boolean ownNumber = msisdn.equals(CameroonPhone.msisdn(me.getPhone()));
        String receiver = ownNumber ? me.getFullName() : blankToNull(name);
        String text = blankToNull(note);
        String reference = (ownNumber ? "Withdrawal to " : "Sent to ") + channel.label() + " · " + maskPhone(msisdn)
                + (text == null ? "" : " · " + text);
        return momo.startPayout(userId, wallet.getId(), scopedKey(userId, clientKey), value, wallet.getCurrency(),
                channel, msisdn, receiver, reference.length() > 140 ? reference.substring(0, 140) : reference);
    }

    private void requireLive() {
        if (!payunit.configured()) {
            throw new InvalidRequestException("Mobile money is not connected yet");
        }
    }

    /** With real mobile money on, the simulated top-up / cash-out would create or destroy money: off. */
    private void requireSimulated() {
        if (payunit.configured()) {
            throw new InvalidRequestException("Please update the app: top-ups and withdrawals now go through mobile money");
        }
    }

    private static void requireXaf(Account wallet) {
        if (!"XAF".equals(wallet.getCurrency())) {
            throw new InvalidRequestException("Mobile money works with FCFA (XAF) wallets only");
        }
    }

    private static String mobileNumber(String phone, Channel channel) {
        if (channel != Channel.MTN_MOMO && channel != Channel.ORANGE_MONEY) {
            throw new InvalidRequestException("Choose MTN Mobile Money or Orange Money");
        }
        String msisdn = CameroonPhone.msisdn(phone);
        if (msisdn.isEmpty()) {
            throw new InvalidRequestException("Enter a valid Cameroon mobile number, like 650 31 88 56");
        }
        Channel network = CameroonPhone.network(msisdn);
        if (network != null && network != channel) {
            throw new InvalidRequestException("That number is " + network.label() + ". Choose " + network.label() + ".");
        }
        return msisdn;
    }

    /** Lets the app show "You are sending to Bob M." before the user confirms with their PIN. */
    public Recipient lookup(UUID userId, String identifier) {
        User user = findRecipient(identifier);
        if (user.getId().equals(userId)) {
            throw new InvalidRequestException("That is your own account");
        }
        return new Recipient(user.getId(), user.getFullName(), maskPhone(user.getPhone()),
                wallet(user.getId()).getCurrency());
    }

    /**
     * The user's history, built from their ledger lines (which carry the running balance) joined
     * with the transactions, the account on the other side and its owner. Four queries, no N+1.
     */
    public List<ActivityItem> activity(UUID userId, int limit) {
        if (limit < 1 || limit > 100) {
            throw new InvalidRequestException("limit must be between 1 and 100");
        }
        Account wallet = wallet(userId);
        List<LedgerEntry> lines = entries.findByAccountIdOrderByCreatedAtDesc(wallet.getId(), PageRequest.of(0, limit));
        Map<UUID, Transaction> txById = transactions.findAllById(
                        lines.stream().map(LedgerEntry::getTransactionId).toList())
                .stream().collect(Collectors.toMap(Transaction::getId, Function.identity()));
        Map<UUID, Account> accountById = accounts.findByIdIn(txById.values().stream()
                        .flatMap(t -> Stream.of(t.getDebitAccountId(), t.getCreditAccountId())).toList())
                .stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        Map<UUID, User> ownerById = users.findAllById(accountById.values().stream()
                        .map(Account::getOwnerUserId).filter(java.util.Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));

        return lines.stream().map(line -> {
            Transaction tx = txById.get(line.getTransactionId());
            boolean in = line.getDirection() == EntryDirection.CREDIT;
            UUID otherId = in ? tx.getDebitAccountId() : tx.getCreditAccountId();
            String kind;
            String counterparty;
            String handle = null;
            String note = null;
            if (tx.getType() == TransactionType.TRANSFER) {
                kind = in ? "RECEIVED" : "SENT";
                Account other = accountById.get(otherId);
                counterparty = other == null ? "Unknown" : other.getOwnerName();
                User owner = other == null ? null : ownerById.get(other.getOwnerUserId());
                handle = owner == null ? null : owner.getPhone();
                note = tx.getReference();
            } else {
                kind = tx.getType().name();
                counterparty = tx.getReference();
            }
            return new ActivityItem(tx.getId(), kind, in ? "IN" : "OUT", line.getAmount(), tx.getCurrency(),
                    counterparty, handle, note, line.getBalanceAfter(), line.getCreatedAt());
        }).toList();
    }

    /**
     * Totals for the statistics screen, worked out in the user's own time zone (so "today" means their
     * today). Loads this wallet's ledger lines since the start of last year and sums them in memory: fine
     * for a personal wallet. At scale you would keep a daily totals table updated as payments post.
     */
    public Stats stats(UUID userId, String timeZone) {
        ZoneId zone;
        try {
            zone = timeZone == null || timeZone.isBlank() ? ZoneOffset.UTC : ZoneId.of(timeZone);
        } catch (DateTimeException e) {
            throw new InvalidRequestException("Unknown time zone: " + timeZone);
        }
        Account wallet = wallet(userId);
        LocalDate today = LocalDate.now(zone);
        LocalDate sixMonthsStart = today.withDayOfMonth(1).minusMonths(5);
        LocalDate lastYearStart = today.withDayOfYear(1).minusYears(1);
        LocalDate from = sixMonthsStart.isBefore(lastYearStart) ? sixMonthsStart : lastYearStart;
        List<LedgerEntry> lines = entries.findByAccountIdAndCreatedAtGreaterThanEqual(
                wallet.getId(), from.atStartOfDay(zone).toInstant());

        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate yearStart = today.withDayOfYear(1);
        Map<String, PeriodTotals> periods = new LinkedHashMap<>();
        periods.put("TODAY", totals(lines, zone, today, today.plusDays(1), today.minusDays(1)));
        periods.put("WEEK", totals(lines, zone, weekStart, weekStart.plusWeeks(1), weekStart.minusWeeks(1)));
        periods.put("MONTH", totals(lines, zone, monthStart, monthStart.plusMonths(1), monthStart.minusMonths(1)));
        periods.put("YEAR", totals(lines, zone, yearStart, yearStart.plusYears(1), yearStart.minusYears(1)));

        List<MonthTotals> months = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            LocalDate start = sixMonthsStart.plusMonths(i);
            BigDecimal[] sums = sum(lines, zone, start, start.plusMonths(1));
            months.add(new MonthTotals(YearMonth.from(start).toString(), sums[0], sums[1]));
        }
        return new Stats(wallet.getCurrency(), wallet.getBalance(), periods, months);
    }

    private static PeriodTotals totals(List<LedgerEntry> lines, ZoneId zone, LocalDate start, LocalDate end,
                                       LocalDate previousStart) {
        BigDecimal[] now = sum(lines, zone, start, end);
        BigDecimal[] before = sum(lines, zone, previousStart, start);
        return new PeriodTotals(now[0], now[1], before[0], before[1]);
    }

    /** [money in, money out] for lines in [start, end). */
    private static BigDecimal[] sum(List<LedgerEntry> lines, ZoneId zone, LocalDate start, LocalDate end) {
        Instant from = start.atStartOfDay(zone).toInstant();
        Instant to = end.atStartOfDay(zone).toInstant();
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        for (LedgerEntry e : lines) {
            if (!e.getCreatedAt().isBefore(from) && e.getCreatedAt().isBefore(to)) {
                if (e.getDirection() == EntryDirection.CREDIT) {
                    in = in.add(e.getAmount());
                } else {
                    out = out.add(e.getAmount());
                }
            }
        }
        return new BigDecimal[] {in, out};
    }

    /** Only verified customers can be paid; an account that never confirmed its email is treated as unknown. */
    private User findRecipient(String identifier) {
        return userService.findByIdentifier(identifier)
                .filter(User::isEmailVerified)
                .orElseThrow(() -> new NotFoundException("Recipient", identifier));
    }

    private void checkLimit(BigDecimal amount) {
        if (amount != null && amount.compareTo(maxAmount) > 0) {
            throw new InvalidRequestException("The maximum per transaction is " + maxAmount.toPlainString());
        }
    }

    private static void requireChannel(Channel channel) {
        if (channel == null) {
            throw new InvalidRequestException("Choose a payment method");
        }
    }

    /** Idempotency keys are per user, so one user's key can never collide with another user's. */
    private static String scopedKey(UUID userId, String clientKey) {
        if (clientKey == null || !CLIENT_KEY.matcher(clientKey).matches()) {
            throw new InvalidRequestException("Idempotency-Key must be 8-50 letters, digits, '-' or '_'");
        }
        return userId + ":" + clientKey;
    }

    private static String describe(Channel channel, String account) {
        String acct = blankToNull(account);
        return acct == null ? channel.label() : channel.label() + " · " + maskPhone(acct.trim());
    }

    static String maskPhone(String phone) {
        if (phone.length() <= 4) {
            return phone;
        }
        return "•".repeat(Math.min(phone.length() - 4, 6)) + phone.substring(phone.length() - 4);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
