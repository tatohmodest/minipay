package com.minipay.repository;

import com.minipay.domain.Transaction;
import com.minipay.domain.TransactionType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    /** A transfer with the same sender, receiver and amount since `after` (double-tap protection). */
    boolean existsByTypeAndDebitAccountIdAndCreditAccountIdAndAmountAndCreatedAtAfter(
            com.minipay.domain.TransactionType type, UUID debitAccountId, UUID creditAccountId,
            java.math.BigDecimal amount, Instant after);

    List<Transaction> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<Transaction> findByTypeOrderByCreatedAtDesc(TransactionType type, Pageable pageable);

    List<Transaction> findByCurrencyAndCreatedAtGreaterThanEqual(String currency, Instant since);

    /** Count and volume per transaction type and currency: one GROUP BY query, done by the database. */
    interface TypeTotals {
        TransactionType getType();
        String getCurrency();
        long getCount();
        BigDecimal getVolume();
    }

    @Query("select t.type as type, t.currency as currency, count(t) as count, sum(t.amount) as volume "
            + "from Transaction t group by t.type, t.currency")
    List<TypeTotals> totalsByType();
}
