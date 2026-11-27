package com.minipay.service;

import com.minipay.domain.User;
import com.minipay.exception.AccountFrozenException;
import com.minipay.exception.ConflictException;
import com.minipay.exception.EmailNotVerifiedException;
import com.minipay.exception.IncorrectPinException;
import com.minipay.exception.InvalidRequestException;
import com.minipay.exception.NotFoundException;
import com.minipay.exception.PinLockedException;
import com.minipay.exception.UnauthorizedException;
import com.minipay.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class UserService {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9]{8,15}$");
    private static final Pattern PIN = Pattern.compile("^[0-9]{4}$");

    private final UserRepository users;
    private final AccountService accounts;
    private final PasswordEncoder encoder;

    public UserService(UserRepository users, AccountService accounts, PasswordEncoder encoder) {
        this.users = users;
        this.accounts = accounts;
        this.encoder = encoder;
    }

    /** Creates the user and their wallet in one transaction: you never get a user without a wallet. */
    @Transactional
    public User signUp(String fullName, String email, String phone, String password, String pin, String currency) {
        String name = fullName == null ? "" : fullName.trim();
        if (name.length() < 2) {
            throw new InvalidRequestException("Please enter your full name");
        }
        String normalizedEmail = normalizeEmail(email);
        String normalizedPhone = normalizePhone(phone);
        if (password == null || password.length() < 8) {
            throw new InvalidRequestException("Password must be at least 8 characters");
        }
        if (pin == null || !PIN.matcher(pin).matches()) {
            throw new InvalidRequestException("PIN must be exactly 4 digits");
        }
        if (users.existsByEmail(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }
        if (users.existsByPhone(normalizedPhone)) {
            throw new ConflictException("An account with this phone number already exists");
        }
        try {
            User user = users.saveAndFlush(new User(name, normalizedEmail, normalizedPhone,
                    encoder.encode(password), encoder.encode(pin)));
            accounts.open(user.getId(), name, currency == null ? "XAF" : currency);
            return user;
        } catch (DataIntegrityViolationException e) {
            // Two sign-ups with the same email at the same instant: the UNIQUE constraint decides.
            throw new ConflictException("An account with this email or phone already exists");
        }
    }

    /** Same error for "no such user" and "wrong password", so attackers cannot probe which emails exist. */
    @Transactional(readOnly = true)
    public User authenticate(String emailOrPhone, String password) {
        Optional<User> user = findByIdentifier(emailOrPhone);
        if (user.isEmpty() || password == null || !encoder.matches(password, user.get().getPasswordHash())) {
            throw new UnauthorizedException("Incorrect email/phone or password");
        }
        // Checked AFTER the password, so this message never reveals anything to someone without it.
        if (!user.get().isEmailVerified()) {
            throw new EmailNotVerifiedException(maskEmail(user.get().getEmail()));
        }
        return user.get();
    }

    /** Frozen accounts can look but not move money (in or out). */
    @Transactional(readOnly = true)
    public void requireActive(UUID userId, boolean self) {
        if (get(userId).isFrozen()) {
            throw new AccountFrozenException(self);
        }
    }

    /** "alice@example.test" -> "a••••@example.test" */
    public static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) {
            return "•••" + email.substring(Math.max(at, 0));
        }
        return email.charAt(0) + "•".repeat(Math.min(at - 1, 6)) + email.substring(at);
    }

    /**
     * Checks the transaction PIN. noRollbackFor matters: the wrong-attempt counter must be SAVED even
     * though we throw, otherwise the lockout would never trigger.
     */
    @Transactional(noRollbackFor = IncorrectPinException.class)
    public void verifyPin(UUID userId, String pin) {
        User user = users.findByIdForUpdate(userId).orElseThrow(() -> new NotFoundException("User", userId));
        Instant now = Instant.now();
        if (user.isPinLocked(now)) {
            throw new PinLockedException(user.getPinLockedUntil());
        }
        if (pin == null || !encoder.matches(pin, user.getPinHash())) {
            throw new IncorrectPinException(user.registerFailedPin(now));
        }
        user.registerSuccessfulPin();
    }

    @Transactional(readOnly = true)
    public Optional<User> findById(UUID userId) {
        return users.findById(userId);
    }

    @Transactional(readOnly = true)
    public User get(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
    }

    /** Finds a user by email or phone number, whichever the person typed. */
    @Transactional(readOnly = true)
    public Optional<User> findByIdentifier(String emailOrPhone) {
        if (emailOrPhone == null || emailOrPhone.isBlank()) {
            return Optional.empty();
        }
        String value = emailOrPhone.trim();
        if (value.contains("@")) {
            return users.findByEmail(value.toLowerCase(Locale.ROOT));
        }
        String phone = stripPhone(value);
        return PHONE.matcher(phone).matches() ? users.findByPhone(phone) : Optional.empty();
    }

    static String normalizeEmail(String email) {
        String value = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(value).matches()) {
            throw new InvalidRequestException("Please enter a valid email address");
        }
        return value;
    }

    static String normalizePhone(String phone) {
        String value = stripPhone(phone == null ? "" : phone);
        if (!PHONE.matcher(value).matches()) {
            throw new InvalidRequestException("Please enter a valid phone number (8 to 15 digits)");
        }
        return value;
    }

    /** "+237 6 77-12-34-56" -> "+237677123456" so the same number always matches. */
    private static String stripPhone(String phone) {
        return phone.replaceAll("[\\s().-]", "");
    }
}
