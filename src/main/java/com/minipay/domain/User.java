package com.minipay.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** A person who signs in. Table is "app_users" because "user" is a reserved word in SQL. */
@Entity
@Table(name = "app_users")
public class User {

    public static final int MAX_PIN_ATTEMPTS = 5;
    public static final Duration PIN_LOCK_DURATION = Duration.ofMinutes(15);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, length = 254, unique = true)
    private String email;

    @Column(nullable = false, length = 20, unique = true)
    private String phone;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    /** The 4-digit PIN that confirms money leaving the wallet, BCrypt-hashed like the password. */
    @Column(name = "pin_hash", nullable = false, length = 100)
    private String pinHash;

    @Column(name = "pin_failed_attempts", nullable = false)
    private int pinFailedAttempts;

    @Column(name = "pin_locked_until")
    private Instant pinLockedUntil;

    /** Set once the user enters the code we emailed; until then they cannot sign in. */
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.USER;

    /** Frozen by an admin: the user can sign in and look, but no money can move in or out. */
    @Column(nullable = false)
    private boolean frozen;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected User() {
        // required by JPA
    }

    public static User admin(String fullName, String email, String phone, String passwordHash, String pinHash) {
        User u = new User(fullName, email, phone, passwordHash, pinHash);
        u.role = Role.ADMIN;
        u.emailVerified = true;
        return u;
    }

    public void markEmailVerified() { this.emailVerified = true; }

    public void changePassword(String newPasswordHash) { this.passwordHash = newPasswordHash; }

    /** A new PIN also clears any lockout: the user just proved who they are with an emailed code. */
    public void changePin(String newPinHash) {
        this.pinHash = newPinHash;
        registerSuccessfulPin();
    }
    public void freeze() { this.frozen = true; }
    public void unfreeze() { this.frozen = false; }
    public boolean isAdmin() { return role == Role.ADMIN; }
    public boolean isEmailVerified() { return emailVerified; }
    public boolean isFrozen() { return frozen; }
    public Role getRole() { return role; }

    public User(String fullName, String email, String phone, String passwordHash, String pinHash) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.passwordHash = passwordHash;
        this.pinHash = pinHash;
        this.createdAt = Instant.now();
    }

    public boolean isPinLocked(Instant now) {
        return pinLockedUntil != null && now.isBefore(pinLockedUntil);
    }

    /** Records a wrong PIN; after MAX_PIN_ATTEMPTS the PIN is locked for a while. Returns attempts left. */
    public int registerFailedPin(Instant now) {
        pinFailedAttempts++;
        if (pinFailedAttempts >= MAX_PIN_ATTEMPTS) {
            pinLockedUntil = now.plus(PIN_LOCK_DURATION);
            pinFailedAttempts = 0;
            return 0;
        }
        return MAX_PIN_ATTEMPTS - pinFailedAttempts;
    }

    public void registerSuccessfulPin() {
        pinFailedAttempts = 0;
        pinLockedUntil = null;
    }

    public UUID getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getPasswordHash() { return passwordHash; }
    public String getPinHash() { return pinHash; }
    public Instant getPinLockedUntil() { return pinLockedUntil; }
    public Instant getCreatedAt() { return createdAt; }
}
