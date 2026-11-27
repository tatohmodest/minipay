package com.minipay.admin;

import com.minipay.domain.Account;
import com.minipay.domain.AccountType;
import com.minipay.domain.EntryDirection;
import com.minipay.domain.PaymentRequestStatus;
import com.minipay.domain.Transaction;
import com.minipay.domain.TransactionType;
import com.minipay.domain.User;
import com.minipay.exception.ForbiddenException;
import com.minipay.exception.InvalidRequestException;
import com.minipay.exception.NotFoundException;
import com.minipay.repository.AccountRepository;
import com.minipay.repository.LedgerEntryRepository;
import com.minipay.repository.PaymentRequestRepository;
import com.minipay.repository.TransactionRepository;
import com.minipay.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Back-office views. Every method first checks, in the database, that the caller is still an admin
 * (defence in depth: the token's "admin" scope could be up to 2 hours old).
 */
@Service
@Transactional(readOnly = true)
public class AdminService {

    private final UserRepository users;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final LedgerEntryRepository entries;
    private final PaymentRequestRepository requests;

    public AdminService(UserRepository users, AccountRepository accounts, TransactionRepository transactions,
                        LedgerEntryRepository entries, PaymentRequestRepository requests) {
        this.users = users;
        this.accounts = accounts;
        this.transactions = transactions;
        this.entries = entries;
        this.requests = requests;
    }

    public record MoneyByCurrency(String currency, BigDecimal amount) {
    }

    public record TypeRow(String type, String currency, long count, BigDecimal volume) {
    }

    public record DayRow(String date, BigDecimal volume, BigDecimal fees, long count) {
    }

    public record Overview(long users, long verifiedUsers, long frozenUsers, long pendingRequests,
                           List<MoneyByCurrency> customerFunds, List<MoneyByCurrency> feesEarned,
                           List<MoneyByCurrency> settlement, List<TypeRow> byType, List<DayRow> last14Days,
                           String dailyCurrency, BigDecimal totalDebits, BigDecimal totalCredits, boolean ledgerBalanced) {
    }

    public record UserRow(UUID id, String fullName, String email, String phone, String role, boolean emailVerified,
                          boolean frozen, String currency, BigDecimal balance, Instant createdAt) {
    }

    public record TxRow(UUID id, String type, String status, BigDecimal amount, BigDecimal fee, String currency,
                        String from, String to, String reference, Instant createdAt) {
    }

    public Overview overview(UUID adminId, String currency) {
        requireAdmin(adminId);
        BigDecimal debits = entries.sumByDirection(EntryDirection.DEBIT);
        BigDecimal credits = entries.sumByDirection(EntryDirection.CREDIT);
        List<TypeRow> byType = transactions.totalsByType().stream()
                .map(t -> new TypeRow(t.getType().name(), t.getCurrency(), t.getCount(), t.getVolume()))
                .sorted((a, b) -> a.type().compareTo(b.type()))
                .toList();
        return new Overview(users.count(), users.countByEmailVerifiedTrue(), users.countByFrozenTrue(),
                requests.countByStatus(PaymentRequestStatus.PENDING),
                totals(AccountType.USER), balances(AccountType.REVENUE), balances(AccountType.SETTLEMENT),
                byType, daily(currency), currency, debits, credits, debits.compareTo(credits) == 0);
    }

    public List<UserRow> users(UUID adminId, String query, int limit) {
        requireAdmin(adminId);
        PageRequest page = PageRequest.of(0, Math.min(Math.max(limit, 1), 200));
        List<User> found = query == null || query.isBlank()
                ? users.findAllByOrderByCreatedAtDesc(page)
                : users.search("%" + query.trim().toLowerCase(Locale.ROOT) + "%", page);
        Map<UUID, Account> walletByOwner = accounts.findByOwnerUserIdIn(found.stream().map(User::getId).toList())
                .stream().collect(Collectors.toMap(Account::getOwnerUserId, Function.identity(), (a, b) -> a));
        return found.stream().map(u -> {
            Account w = walletByOwner.get(u.getId());
            return new UserRow(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole().name(),
                    u.isEmailVerified(), u.isFrozen(), w == null ? null : w.getCurrency(),
                    w == null ? BigDecimal.ZERO : w.getBalance(), u.getCreatedAt());
        }).toList();
    }

    public List<TxRow> transactions(UUID adminId, String type, int limit) {
        requireAdmin(adminId);
        PageRequest page = PageRequest.of(0, Math.min(Math.max(limit, 1), 200));
        List<Transaction> list;
        if (type == null || type.isBlank() || type.equalsIgnoreCase("ALL")) {
            list = transactions.findAllByOrderByCreatedAtDesc(page);
        } else {
            TransactionType t;
            try {
                t = TransactionType.valueOf(type.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new InvalidRequestException("Unknown transaction type: " + type);
            }
            list = transactions.findByTypeOrderByCreatedAtDesc(t, page);
        }
        Map<UUID, Account> byId = accounts.findByIdIn(list.stream()
                        .flatMap(t -> Stream.of(t.getDebitAccountId(), t.getCreditAccountId())).distinct().toList())
                .stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        return list.stream().map(t -> new TxRow(t.getId(), t.getType().name(), t.getStatus().name(), t.getAmount(),
                t.getFee(), t.getCurrency(), name(byId.get(t.getDebitAccountId())), name(byId.get(t.getCreditAccountId())),
                t.getReference(), t.getCreatedAt())).toList();
    }

    @Transactional
    public UserRow setFrozen(UUID adminId, UUID userId, boolean frozen) {
        requireAdmin(adminId);
        User user = users.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
        if (user.isAdmin()) {
            throw new ForbiddenException("Admin accounts can't be frozen here");
        }
        if (frozen) {
            user.freeze();
        } else {
            user.unfreeze();
        }
        Account w = accounts.findFirstByOwnerUserId(userId).orElse(null);
        return new UserRow(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(), user.getRole().name(),
                user.isEmailVerified(), user.isFrozen(), w == null ? null : w.getCurrency(),
                w == null ? BigDecimal.ZERO : w.getBalance(), user.getCreatedAt());
    }

    private void requireAdmin(UUID adminId) {
        User u = users.findById(adminId).orElseThrow(() -> new ForbiddenException("Admins only"));
        if (!u.isAdmin()) {
            throw new ForbiddenException("Admins only");
        }
    }

    private List<MoneyByCurrency> totals(AccountType type) {
        return accounts.totalBalanceByCurrency(type).stream()
                .map(t -> new MoneyByCurrency(t.getCurrency(), t.getTotal())).toList();
    }

    private List<MoneyByCurrency> balances(AccountType type) {
        return accounts.findByType(type).stream()
                .map(a -> new MoneyByCurrency(a.getCurrency(), a.getBalance())).toList();
    }

    /** Payment volume (everything except fees) and fees per day for the last 14 days, in UTC. */
    private List<DayRow> daily(String currency) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate start = today.minusDays(13);
        List<Transaction> recent = transactions.findByCurrencyAndCreatedAtGreaterThanEqual(
                currency, start.atStartOfDay(ZoneOffset.UTC).toInstant());
        List<DayRow> rows = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            LocalDate day = start.plusDays(i);
            BigDecimal volume = BigDecimal.ZERO;
            BigDecimal fees = BigDecimal.ZERO;
            long count = 0;
            for (Transaction t : recent) {
                if (LocalDate.ofInstant(t.getCreatedAt(), ZoneOffset.UTC).equals(day)) {
                    if (t.getType() == TransactionType.FEE) {
                        fees = fees.add(t.getAmount());
                    } else {
                        volume = volume.add(t.getAmount());
                        count++;
                    }
                }
            }
            rows.add(new DayRow(day.toString(), volume, fees, count));
        }
        return rows;
    }

    private static String name(Account a) {
        if (a == null) {
            return "Unknown";
        }
        return switch (a.getType()) {
            case SETTLEMENT -> "Outside world (" + a.getCurrency() + ")";
            case REVENUE -> "MiniPay fees";
            case USER -> a.getOwnerName();
        };
    }
}
