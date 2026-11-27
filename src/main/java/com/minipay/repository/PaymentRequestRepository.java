package com.minipay.repository;

import com.minipay.domain.PaymentRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRequestRepository extends JpaRepository<PaymentRequest, UUID> {

    @Query("select r from PaymentRequest r where r.payerUserId = :userId or r.requesterUserId = :userId "
            + "order by r.createdAt desc")
    List<PaymentRequest> findInvolving(@Param("userId") UUID userId, Pageable pageable);

    long countByStatus(com.minipay.domain.PaymentRequestStatus status);

    /** Locks the request so "pay" and "cancel" clicked at the same time cannot both succeed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PaymentRequest r where r.id = :id")
    Optional<PaymentRequest> findByIdForUpdate(@Param("id") UUID id);
}
