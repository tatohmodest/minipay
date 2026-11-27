package com.minipay.domain;

import com.minipay.exception.ConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * "Receive money": the requester asks the payer for an amount. It is a small state machine:
 * PENDING -> PAID | DECLINED | CANCELLED, and nothing ever leaves a final state.
 */
@Entity
@Table(name = "payment_requests")
public class PaymentRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "requester_user_id", nullable = false, updatable = false)
    private UUID requesterUserId;

    @Column(name = "payer_user_id", nullable = false, updatable = false)
    private UUID payerUserId;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(length = 140, updatable = false)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentRequestStatus status;

    @Column(name = "transaction_id")
    private UUID transactionId;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentRequest() {
        // required by JPA
    }

    public PaymentRequest(UUID requesterUserId, UUID payerUserId, BigDecimal amount, String currency, String note) {
        this.requesterUserId = requesterUserId;
        this.payerUserId = payerUserId;
        this.amount = amount;
        this.currency = currency;
        this.note = note;
        this.status = PaymentRequestStatus.PENDING;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void markPaid(UUID transactionId) {
        requirePending();
        this.status = PaymentRequestStatus.PAID;
        this.transactionId = transactionId;
        this.updatedAt = Instant.now();
    }

    public void decline() {
        requirePending();
        this.status = PaymentRequestStatus.DECLINED;
        this.updatedAt = Instant.now();
    }

    public void cancel() {
        requirePending();
        this.status = PaymentRequestStatus.CANCELLED;
        this.updatedAt = Instant.now();
    }

    private void requirePending() {
        if (status != PaymentRequestStatus.PENDING) {
            throw new ConflictException("Request already " + status.name().toLowerCase());
        }
    }

    public UUID getId() { return id; }
    public UUID getRequesterUserId() { return requesterUserId; }
    public UUID getPayerUserId() { return payerUserId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getNote() { return note; }
    public PaymentRequestStatus getStatus() { return status; }
    public UUID getTransactionId() { return transactionId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
