package com.minipay.repository;

import com.minipay.domain.EntryDirection;
import com.minipay.domain.LedgerEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    List<LedgerEntry> findByAccountIdOrderByCreatedAtDesc(UUID accountId, Pageable pageable);

    List<LedgerEntry> findByTransactionId(UUID transactionId);

    /** Every line on one account since a moment; feeds the statistics screen. */
    List<LedgerEntry> findByAccountIdAndCreatedAtGreaterThanEqual(UUID accountId, Instant since);

    /** Total of all entries in one direction; used to prove debits == credits. */
    @Query("select coalesce(sum(e.amount), 0) from LedgerEntry e where e.direction = :direction")
    BigDecimal sumByDirection(@Param("direction") EntryDirection direction);
}
