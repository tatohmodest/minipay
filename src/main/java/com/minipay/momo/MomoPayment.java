package com.minipay.momo;

import com.minipay.domain.Channel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One real mobile-money movement and the state of its saga.
 * <pre>
 * COLLECTION: PENDING (prompt on the phone) -> SUCCESS (wallet credited) | FAILED (nothing happened)
 * PAYOUT:     PENDING (wallet already debited, PayUnit sending) -> SUCCESS | FAILED (wallet refunded)
 * </pre>
 */
@Entity
@Table(name = "momo_payments")
public class MomoPayment {

    public enum Kind { COLLECTION, PAYOUT }

    public enum Status { PENDING, SUCCESS, FAILED }

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Kind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Status status;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal fee = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Channel channel;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(name = "beneficiary_name", length = 80)
    private String beneficiaryName;

    @Column(nullable = false, length = 40, unique = true)
    private String reference;

    @Column(name = "pay_token", length = 100)
    private String payToken;

    @Column(name = "idempotency_key", nullable = false, length = 140, unique = true)
    private String idempotencyKey;

    @Column(name = "transaction_id")
    private UUID transactionId;

    @Column(name = "refund_transaction_id")
    private UUID refundTransactionId;

    @Column(length = 300)
    private String message;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MomoPayment() {
        // JPA
    }

    public MomoPayment(Kind kind, UUID userId, UUID accountId, BigDecimal amount, String currency, Channel channel,
                       String phone, String beneficiaryName, String idempotencyKey) {
        this.id = UUID.randomUUID();
        this.kind = kind;
        this.status = Status.PENDING;
        this.userId = userId;
        this.accountId = accountId;
        this.amount = amount;
        this.currency = currency;
        this.channel = channel;
        this.phone = phone;
        this.beneficiaryName = beneficiaryName;
        this.idempotencyKey = idempotencyKey;
        // Short, unique, only letters and digits: PayUnit accepts it as transaction_id.
        this.reference = "MP" + id.toString().replace("-", "").substring(0, 24).toUpperCase();
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void attachLedger(UUID transactionId, BigDecimal fee) {
        this.transactionId = transactionId;
        this.fee = fee;
        touch();
    }

    public void attachPayToken(String payToken) {
        this.payToken = payToken;
        touch();
    }

    public void note(String message) {
        this.message = message == null ? null : (message.length() > 300 ? message.substring(0, 300) : message);
        touch();
    }

    public void succeed() {
        this.status = Status.SUCCESS;
        touch();
    }

    public void fail(String message, UUID refundTransactionId) {
        this.status = Status.FAILED;
        this.refundTransactionId = refundTransactionId;
        note(message);
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }

    public boolean isPending() { return status == Status.PENDING; }

    public UUID getId() { return id; }
    public Kind getKind() { return kind; }
    public Status getStatus() { return status; }
    public UUID getUserId() { return userId; }
    public UUID getAccountId() { return accountId; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getFee() { return fee; }
    public String getCurrency() { return currency; }
    public Channel getChannel() { return channel; }
    public String getPhone() { return phone; }
    public String getBeneficiaryName() { return beneficiaryName; }
    public String getReference() { return reference; }
    public String getPayToken() { return payToken; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public UUID getTransactionId() { return transactionId; }
    public UUID getRefundTransactionId() { return refundTransactionId; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
