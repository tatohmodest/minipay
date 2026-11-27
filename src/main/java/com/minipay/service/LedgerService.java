package com.minipay.service;

import com.minipay.domain.Account;
import com.minipay.domain.AccountType;
import com.minipay.domain.EntryDirection;
import com.minipay.domain.LedgerEntry;
import com.minipay.domain.Transaction;
import com.minipay.domain.TransactionType;
import com.minipay.exception.CurrencyMismatchException;
import com.minipay.exception.InvalidRequestException;
import com.minipay.exception.NotFoundException;
import com.minipay.repository.AccountRepository;
import com.minipay.repository.LedgerEntryRepository;
import com.minipay.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * The only class that changes balances. Everything here runs in ONE database transaction:
 * either the transaction row, both ledger entries and both balance updates are saved, or none are.
 */
@Service
public class LedgerService {

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final LedgerEntryRepository entries;

    public LedgerService(AccountRepository accounts, TransactionRepository transactions, LedgerEntryRepository entries) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.entries = entries;
    }

    /**
     * A payment plus its fee, atomically: the main movement, then (if fee > 0) a FEE movement from
     * feePayerId to the REVENUE account. Both join ONE database transaction, so if the fee can't be
     * paid (e.g. not enough money for amount + fee) the payment is rolled back too.
     */
    @Transactional
    public Transaction moveWithFee(TransactionType type, UUID fromId, UUID toId, BigDecimal amount, BigDecimal fee,
                                   UUID feePayerId, String currency, String idempotencyKey, String requestHash,
                                   String reference, String feeReference) {
        Transaction main = move(type, fromId, toId, amount, currency, idempotencyKey, requestHash, reference);
        if (fee.signum() > 0) {
            UUID revenueId = accounts.findFirstByTypeAndCurrency(AccountType.REVENUE, currency)
                    .orElseThrow(() -> new NotFoundException("Revenue account", currency)).getId();
            // The fee gets its own derived idempotency key, so a replay of the payment never re-charges it.
            Transaction feeTx = move(TransactionType.FEE, feePayerId, revenueId, fee, currency,
                    idempotencyKey + ":fee", requestHash, feeReference);
            feeTx.linkTo(main.getId());
            main.recordFee(fee);
        }
        return main;
    }

    @Transactional
    public Transaction move(TransactionType type, UUID fromId, UUID toId, BigDecimal amount, String currency,
                            String idempotencyKey, String requestHash, String reference) {
        if (fromId.equals(toId)) {
            throw new InvalidRequestException("Source and destination accounts must be different");
        }

        // 1. Insert the transaction first. The UNIQUE constraint on idempotency_key means a concurrent
        //    duplicate request blocks here and then fails, before it can touch any balance.
        Transaction tx = transactions.saveAndFlush(
                new Transaction(type, fromId, toId, amount, currency, idempotencyKey, requestHash, reference));

        // 2. Lock both accounts, always in the same order (smallest id first). If request A locked
        //    X then Y while request B locked Y then X, each would wait for the other forever: a deadlock.
        boolean fromFirst = fromId.compareTo(toId) < 0;
        Account first = lock(fromFirst ? fromId : toId);
        Account second = lock(fromFirst ? toId : fromId);
        Account from = fromFirst ? first : second;
        Account to = fromFirst ? second : first;

        requireCurrency(from, currency);
        requireCurrency(to, currency);

        // 3. Move the money. debit() throws InsufficientFundsException, which rolls everything back.
        from.debit(amount);
        to.credit(amount);

        // 4. Double entry: one debit line and one credit line of the same amount.
        entries.save(new LedgerEntry(tx.getId(), from.getId(), EntryDirection.DEBIT, amount, from.getBalance()));
        entries.save(new LedgerEntry(tx.getId(), to.getId(), EntryDirection.CREDIT, amount, to.getBalance()));

        tx.complete();
        // No explicit save of the accounts or tx: they are "managed" entities, so Hibernate writes
        // the changes automatically when the transaction commits (dirty checking).
        return tx;
    }

    private Account lock(UUID id) {
        return accounts.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Account", id));
    }

    private static void requireCurrency(Account account, String currency) {
        if (!account.getCurrency().equals(currency)) {
            throw new CurrencyMismatchException(account.getId(), account.getCurrency(), currency);
        }
    }
}
