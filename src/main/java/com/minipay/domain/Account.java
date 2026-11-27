package com.minipay.domain;

import com.minipay.exception.InsufficientFundsException;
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

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_name", nullable = false, length = 120)
    private String ownerName;

    @Column(nullable = false, length = 3)
    private String currency;

    /** The user who owns this wallet; null for settlement accounts. */
    @Column(name = "owner_user_id")
    private UUID ownerUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    /** Optimistic-locking version: a second safety net on top of the row lock used for transfers. */
    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {
        // required by JPA
    }

    private Account(String ownerName, String currency, AccountType type) {
        this.ownerName = ownerName;
        this.currency = currency;
        this.type = type;
        this.createdAt = Instant.now();
    }

    public static Account user(UUID ownerUserId, String ownerName, String currency) {
        Account account = new Account(ownerName, currency, AccountType.USER);
        account.ownerUserId = ownerUserId;
        return account;
    }

    public static Account settlement(String currency) {
        return new Account("SETTLEMENT-" + currency, currency, AccountType.SETTLEMENT);
    }

    public static Account revenue(String currency) {
        return new Account("MiniPay fees " + currency, currency, AccountType.REVENUE);
    }

    /** Take money out. Customer accounts may not go below zero. */
    public void debit(BigDecimal amount) {
        if (type == AccountType.USER && balance.compareTo(amount) < 0) {
            throw new InsufficientFundsException(id, balance, amount);
        }
        balance = balance.subtract(amount);
    }

    /** Put money in. */
    public void credit(BigDecimal amount) {
        balance = balance.add(amount);
    }

    public UUID getId() { return id; }
    public String getOwnerName() { return ownerName; }
    public String getCurrency() { return currency; }
    public UUID getOwnerUserId() { return ownerUserId; }
    public AccountType getType() { return type; }
    public BigDecimal getBalance() { return balance; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}
