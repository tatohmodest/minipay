package com.minipay.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** The pending one-time code for a user's email. One row per user; replaced when a new code is sent. */
@Entity
@Table(name = "email_verifications")
public class EmailVerification {

    public static final Duration TTL = Duration.ofMinutes(10);
    public static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    public static final int MAX_ATTEMPTS = 5;

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "code_hash", nullable = false, length = 100)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    protected EmailVerification() {
        // required by JPA
    }

    public EmailVerification(UUID userId, String codeHash, Instant now) {
        this.userId = userId;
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

    /** Returns how many tries are left after this failure. */
    public int registerFailure() {
        attempts++;
        return Math.max(0, MAX_ATTEMPTS - attempts);
    }

    public UUID getUserId() { return userId; }
    public String getCodeHash() { return codeHash; }
}
