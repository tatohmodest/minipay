package com.minipay.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** A pending "forgot password" or "forgot PIN" code. Same rules as sign-up codes: hashed, 10 min, 5 tries. */
@Entity
@Table(name = "reset_codes")
public class ResetCode {

    public enum Purpose { PASSWORD, PIN }

    public static final Duration TTL = Duration.ofMinutes(10);
    public static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    public static final int MAX_ATTEMPTS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Purpose purpose;

    @Column(name = "code_hash", nullable = false, length = 100)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    protected ResetCode() {
        // required by JPA
    }

    public ResetCode(UUID userId, Purpose purpose, String codeHash, Instant now) {
        this.userId = userId;
        this.purpose = purpose;
        reset(codeHash, now);
    }

    public void reset(String codeHash, Instant now) {
        this.codeHash = codeHash;
        this.expiresAt = now.plus(TTL);
        this.attempts = 0;
        this.lastSentAt = now;
    }

    public boolean isExpired(Instant now) { return !now.isBefore(expiresAt); }
    public boolean canResend(Instant now) { return !now.isBefore(lastSentAt.plus(RESEND_COOLDOWN)); }
    public boolean attemptsExhausted() { return attempts >= MAX_ATTEMPTS; }

    public int registerFailure() {
        attempts++;
        return Math.max(0, MAX_ATTEMPTS - attempts);
    }

    public UUID getUserId() { return userId; }
    public String getCodeHash() { return codeHash; }
}
