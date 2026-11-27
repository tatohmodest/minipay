package com.minipay.service;

import com.minipay.domain.ResetCode;
import com.minipay.domain.ResetCode.Purpose;
import com.minipay.domain.User;
import com.minipay.exception.ApiException;
import com.minipay.exception.InvalidRequestException;
import com.minipay.exception.NotFoundException;
import com.minipay.mail.EmailSender;
import com.minipay.repository.ResetCodeRepository;
import com.minipay.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * "Forgot password" (signed out) and "forgot PIN" (signed in). Both email a 6-digit code: SecureRandom,
 * stored as a BCrypt hash, valid 10 minutes, 5 tries, one resend a minute.
 */
@Service
public class ResetService {

    private final SecureRandom random = new SecureRandom();
    private final ResetCodeRepository codes;
    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder encoder;
    private final EmailSender email;

    public ResetService(ResetCodeRepository codes, UserRepository users, UserService userService,
                        PasswordEncoder encoder, EmailSender email) {
        this.codes = codes;
        this.users = users;
        this.userService = userService;
        this.encoder = encoder;
        this.email = email;
    }

    public static class WrongResetCodeException extends ApiException {
        WrongResetCodeException(int left) {
            super(HttpStatus.BAD_REQUEST, "Incorrect code",
                    left > 0 ? "That code is not right. " + left + " attempt" + (left == 1 ? "" : "s") + " left."
                             : "Too many wrong codes. Request a new one.");
        }
    }

    /** Always succeeds from the outside (no hint whether the account exists). */
    @Transactional
    public void requestPasswordReset(String identifier) {
        Optional<User> user = userService.findByIdentifier(identifier).filter(User::isEmailVerified);
        if (user.isEmpty()) {
            return;
        }
        Optional<ResetCode> existing = codes.findByUserIdAndPurpose(user.get().getId(), Purpose.PASSWORD);
        if (existing.isPresent() && !existing.get().canResend(Instant.now())) {
            return; // silently: a code was sent less than a minute ago
        }
        send(user.get(), Purpose.PASSWORD, existing);
    }

    @Transactional(noRollbackFor = WrongResetCodeException.class)
    public void resetPassword(String identifier, String code, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new InvalidRequestException("Password must be at least 8 characters");
        }
        User user = userService.findByIdentifier(identifier)
                .orElseThrow(() -> new InvalidRequestException("Code expired or invalid. Request a new one."));
        check(user.getId(), Purpose.PASSWORD, code);
        users.findById(user.getId()).orElseThrow().changePassword(encoder.encode(newPassword));
    }

    /** Signed-in user forgot their PIN: email a code to the address on the account. */
    @Transactional
    public String requestPinReset(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
        Optional<ResetCode> existing = codes.findByUserIdAndPurpose(userId, Purpose.PIN);
        if (existing.isPresent() && !existing.get().canResend(Instant.now())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Please wait",
                    "You can ask for a new code once a minute.") { };
        }
        send(user, Purpose.PIN, existing);
        return UserService.maskEmail(user.getEmail());
    }

    @Transactional(noRollbackFor = WrongResetCodeException.class)
    public void resetPin(UUID userId, String code, String newPin) {
        if (newPin == null || !newPin.matches("\\d{4}")) {
            throw new InvalidRequestException("PIN must be exactly 4 digits");
        }
        check(userId, Purpose.PIN, code);
        users.findById(userId).orElseThrow().changePin(encoder.encode(newPin));
    }

    private void send(User user, Purpose purpose, Optional<ResetCode> existing) {
        String code = String.format("%06d", random.nextInt(1_000_000));
        Instant now = Instant.now();
        ResetCode row = existing.map(c -> { c.reset(encoder.encode(code), now); return c; })
                .orElseGet(() -> new ResetCode(user.getId(), purpose, encoder.encode(code), now));
        codes.save(row);
        String what = purpose == Purpose.PIN ? "PIN" : "password";
        String text = "Hi " + user.getFullName() + ",\n\nYour MiniPay code is " + code + " to reset your " + what
                + ".\nIt expires in 10 minutes. If you didn't ask for this, ignore this email; nothing has changed.\n";
        email.send(user.getEmail(), "Reset your MiniPay " + what + ": " + code, html(user.getFullName(), code, what), text);
    }

    private void check(UUID userId, Purpose purpose, String code) {
        ResetCode row = codes.findByUserIdAndPurpose(userId, purpose)
                .orElseThrow(() -> new InvalidRequestException("Code expired or invalid. Request a new one."));
        if (row.isExpired(Instant.now()) || row.attemptsExhausted()) {
            throw new InvalidRequestException("Code expired or invalid. Request a new one.");
        }
        if (code == null || !code.matches("\\d{6}") || !encoder.matches(code, row.getCodeHash())) {
            throw new WrongResetCodeException(row.registerFailure());
        }
        codes.delete(row);
    }

    private static String html(String name, String code, String what) {
        String safeName = name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return """
                <div style="font-family:Arial,sans-serif;max-width:440px;margin:auto;padding:24px;background:#f1f3ec;border-radius:20px">
                  <div style="font-weight:800;font-size:18px;margin-bottom:16px">MiniPay</div>
                  <p style="margin:0 0 12px">Hi %s, use this code to reset your %s:</p>
                  <div style="font-size:34px;font-weight:800;letter-spacing:8px;background:#121411;color:#c6f16b;
                              border-radius:16px;padding:18px;text-align:center">%s</div>
                  <p style="color:#6c7266;font-size:13px;margin:14px 0 0">It expires in 10 minutes.
                     If you didn't ask for this, ignore this email; nothing has changed.</p>
                </div>
                """.formatted(safeName, what, code);
    }
}
