package com.minipay;

import com.minipay.domain.Account;
import com.minipay.domain.EntryDirection;
import com.minipay.domain.Transaction;
import com.minipay.exception.CurrencyMismatchException;
import com.minipay.exception.IdempotencyConflictException;
import com.minipay.exception.InsufficientFundsException;
import com.minipay.exception.InvalidRequestException;
import com.minipay.repository.AccountRepository;
import com.minipay.repository.LedgerEntryRepository;
import com.minipay.service.AccountService;
import com.minipay.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"minipay.fees.collection-percent=0", "minipay.fees.payout-percent=0"})
class PaymentServiceTest {

    @Autowired PaymentService payments;
    @Autowired AccountService accountService;
    @Autowired AccountRepository accounts;
    @Autowired LedgerEntryRepository entries;

    @Test
    void depositTransferWithdrawMoveMoneyAndKeepTheLedgerBalanced() {
        Account alice = accountService.open(null, "Alice", "USD");
        Account bob = accountService.open(null, "Bob", "USD");

        payments.deposit(key(), alice.getId(), new BigDecimal("100.00"), "top-up");
        payments.transfer(key(), alice.getId(), bob.getId(), new BigDecimal("30.50"), "usd", "rent");
        payments.withdraw(key(), bob.getId(), new BigDecimal("10"), "cash out");

        assertBalance(alice, "69.50");
        assertBalance(bob, "20.50");
        assertLedgerBalanced();
    }

    @Test
    void transferFailsWithoutEnoughMoneyAndChangesNothing() {
        Account alice = funded("Alice", "XAF", "5000");
        Account bob = accountService.open(null, "Bob", "XAF");

        assertThatThrownBy(() -> payments.transfer(key(), alice.getId(), bob.getId(), new BigDecimal("5001"), "XAF", null))
                .isInstanceOf(InsufficientFundsException.class);

        assertBalance(alice, "5000");
        assertBalance(bob, "0");
    }

    @Test
    void rejectsWrongCurrencyAndTooManyDecimals() {
        Account usd = funded("Alice", "USD", "50");
        Account eur = accountService.open(null, "Bob", "EUR");
        Account xaf = accountService.open(null, "Carol", "XAF");

        assertThatThrownBy(() -> payments.transfer(key(), usd.getId(), eur.getId(), BigDecimal.TEN, "USD", null))
                .isInstanceOf(CurrencyMismatchException.class);
        // XAF has no decimal places; USD has two.
        assertThatThrownBy(() -> payments.deposit(key(), xaf.getId(), new BigDecimal("100.5"), null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> payments.deposit(key(), usd.getId(), new BigDecimal("1.999"), null))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void sameIdempotencyKeyIsAppliedOnlyOnce() {
        Account alice = funded("Alice", "USD", "100");
        Account bob = accountService.open(null, "Bob", "USD");
        String key = key();

        PaymentService.Result first = payments.transfer(key, alice.getId(), bob.getId(), new BigDecimal("40"), "USD", null);
        // Client retries, e.g. after a timeout. "40.00" is the same amount as "40".
        PaymentService.Result retry = payments.transfer(key, alice.getId(), bob.getId(), new BigDecimal("40.00"), "USD", null);

        assertThat(first.replayed()).isFalse();
        assertThat(retry.replayed()).isTrue();
        assertThat(retry.transaction().getId()).isEqualTo(first.transaction().getId());
        assertBalance(alice, "60");
        assertBalance(bob, "40");
    }

    @Test
    void reusingAKeyForADifferentRequestIsRejected() {
        Account alice = funded("Alice", "USD", "100");
        Account bob = accountService.open(null, "Bob", "USD");
        String key = key();

        payments.transfer(key, alice.getId(), bob.getId(), new BigDecimal("40"), "USD", null);

        assertThatThrownBy(() -> payments.transfer(key, alice.getId(), bob.getId(), new BigDecimal("41"), "USD", null))
                .isInstanceOf(IdempotencyConflictException.class);
        assertBalance(alice, "60");
    }

    /**
     * The double-spend test. Alice has 100. Twenty transfers of 10 run at the same moment.
     * Without row locks several threads would read "100", each subtract 10 and write "90".
     * With locks, exactly 10 succeed, 10 fail, and no money is created or lost.
     */
    @Test
    void concurrentTransfersNeverOverdraw() throws Exception {
        Account alice = funded("Alice", "USD", "100");
        Account bob = accountService.open(null, "Bob", "USD");
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                start.await();
                try {
                    payments.transfer(key(), alice.getId(), bob.getId(), BigDecimal.TEN, "USD", null);
                    return true;
                } catch (InsufficientFundsException e) {
                    return false;
                }
            }));
        }
        start.countDown(); // release every thread at once
        int succeeded = 0;
        for (Future<Boolean> r : results) {
            if (r.get(30, TimeUnit.SECONDS)) {
                succeeded++;
            }
        }
        pool.shutdown();

        assertThat(succeeded).isEqualTo(10);
        assertBalance(alice, "0");
        assertBalance(bob, "100");
        assertLedgerBalanced();
    }

    /** Ten simultaneous retries of the SAME request (same key): money moves exactly once. */
    @Test
    void concurrentRetriesWithSameKeyMoveMoneyOnce() throws Exception {
        Account alice = funded("Alice", "USD", "100");
        Account bob = accountService.open(null, "Bob", "USD");
        String key = key();
        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Transaction>> results = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return payments.transfer(key, alice.getId(), bob.getId(), new BigDecimal("25"), "USD", null).transaction();
            }));
        }
        start.countDown();
        UUID firstId = results.get(0).get(30, TimeUnit.SECONDS).getId();
        for (Future<Transaction> r : results) {
            assertThat(r.get(30, TimeUnit.SECONDS).getId()).isEqualTo(firstId);
        }
        pool.shutdown();

        assertBalance(alice, "75");
        assertBalance(bob, "25");
    }

    private Account funded(String owner, String currency, String amount) {
        Account account = accountService.open(null, owner, currency);
        payments.deposit(key(), account.getId(), new BigDecimal(amount), "initial funding");
        return account;
    }

    private void assertBalance(Account account, String expected) {
        BigDecimal actual = accounts.findById(account.getId()).orElseThrow().getBalance();
        assertThat(actual).isEqualByComparingTo(expected);
    }

    private void assertLedgerBalanced() {
        assertThat(entries.sumByDirection(EntryDirection.DEBIT))
                .isEqualByComparingTo(entries.sumByDirection(EntryDirection.CREDIT));
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }
}
