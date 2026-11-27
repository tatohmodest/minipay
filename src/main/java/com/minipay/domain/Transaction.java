package com.minipay.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One money movement. Money always flows from {@code debitAccountId} to {@code creditAccountId}:
 * deposit   = settlement -> user
 * withdrawal = user -> settlement
 * transfer  = user -> user
 */
@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    @Column(name = "debit_account_id", nullable = false)
    private UUID debitAccountId;

    @Column(name = "credit_account_id", nullable = false)
    private UUID creditAccountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    /** Sent by the client; the same key always yields the same transaction. */
    @Column(name = "idempotency_key", nullable = false, length = 100, unique = true)
    private String idempotencyKey;

    /** SHA-256 of the request body, to reject a reused key with a different request. */
    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(length = 140)
    private String reference;

    /** The fee charged with this payment (0 if none). The fee itself is a separate FEE transaction. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal fee = BigDecimal.ZERO;

    /** On a FEE transaction: the deposit/withdrawal it was charged for. */
    @Column(name = "related_transaction_id")
    private UUID relatedTransactionId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Transaction() {
        // required by JPA
    }

    public Transaction(TransactionType type, UUID debitAccountId, UUID creditAccountId, BigDecimal amount,
                       String currency, String idempotencyKey, String requestHash, String reference) {
        this.type = type;
        this.status = TransactionStatus.PENDING;
        this.debitAccountId = debitAccountId;
        this.creditAccountId = creditAccountId;
        this.amount = amount;
        this.currency = currency;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.reference = reference;
        this.createdAt = Instant.now();
    }

    public void complete() {
        this.status = TransactionStatus.COMPLETED;
    }

    public void recordFee(BigDecimal fee) {
        this.fee = fee;
    }

    public void linkTo(UUID relatedTransactionId) {
        this.relatedTransactionId = relatedTransactionId;
    }

    public BigDecimal getFee() { return fee; }
    public UUID getRelatedTransactionId() { return relatedTransactionId; }

    public UUID getId() { return id; }
    public TransactionType getType() { return type; }
    public TransactionStatus getStatus() { return status; }
    public UUID getDebitAccountId() { return debitAccountId; }
    public UUID getCreditAccountId() { return creditAccountId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public String getReference() { return reference; }
    public Instant getCreatedAt() { return createdAt; }
}
