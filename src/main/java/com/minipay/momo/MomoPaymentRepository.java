package com.minipay.momo;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MomoPaymentRepository extends JpaRepository<MomoPayment, UUID> {

    /** Row lock: only one thread (webhook, poll or background check) settles a payment at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MomoPayment m where m.id = :id")
    Optional<MomoPayment> findByIdForUpdate(@Param("id") UUID id);

    Optional<MomoPayment> findByIdempotencyKey(String idempotencyKey);

    Optional<MomoPayment> findByReference(String reference);

    Optional<MomoPayment> findFirstByPayToken(String payToken);

    List<MomoPayment> findByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(MomoPayment.Status status, Instant before,
                                                                         Pageable page);

    List<MomoPayment> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable page);

    /** Same person, same kind, same number, same amount, recently, not failed: a likely double tap. */
    List<MomoPayment> findByUserIdAndKindAndPhoneAndAmountAndCreatedAtAfterAndStatusIn(
            UUID userId, MomoPayment.Kind kind, String phone, java.math.BigDecimal amount, Instant after,
            java.util.Collection<MomoPayment.Status> statuses);
}
