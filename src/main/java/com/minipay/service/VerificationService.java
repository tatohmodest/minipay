package com.minipay.service;

import com.minipay.domain.EmailVerification;
import com.minipay.domain.User;
import com.minipay.exception.ApiException;
import com.minipay.exception.InvalidRequestException;
import com.minipay.mail.EmailSender;
import com.minipay.repository.EmailVerificationRepository;
import com.minipay.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;

/**
 * Email one-time codes (OTP). The code is 6 random digits from SecureRandom (not java.util.Random,
 * which is predictable), stored only as a BCrypt hash, valid 10 minutes, 5 tries, one resend a minute.
 */
@Service
public class VerificationService {

    private final SecureRandom random = new SecureRandom();
    private final EmailVerificationRepository codes;
    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder encoder;
    private final EmailSender email;

    public VerificationService(EmailVerificationRepository codes, UserRepository users, UserService userService,
                               PasswordEncoder encoder, EmailSender email) {
        this.codes = codes;
        this.users = users;
        this.userService = userService;
        this.encoder = encoder;
        this.email = email;
    }

    public static class IncorrectCodeException extends ApiException {
        IncorrectCodeException(int left) {
            super(HttpStatus.BAD_REQUEST, "Incorrect code",
                    left > 0 ? "That code is not right. " + left + " attempt" + (left == 1 ? "" : "s") + " left."
                             : "Too many wrong codes. Request a new one.");
        }
    }

    /** Creates (or replaces) the user's code and emails it. */
    @Transactional
    public void sendCode(User user) {
        String code = String.format("%06d", random.nextInt(1_000_000));
        Instant now = Instant.now();
        EmailVerification row = codes.findById(user.getId())
                .map(existing -> { existing.reset(encoder.encode(code), now); return existing; })
                .orElseGet(() -> new EmailVerification(user.getId(), encoder.encode(code), now));
        codes.save(row);
        email.send(user.getEmail(), "Your MiniPay code: " + code, html(user.getFullName(), code), text(user.getFullName(), code));
    }

    /**
     * "Send me a new code". Always looks the same from outside (no error if the account doesn't exist
     * or is already verified) so it can't be used to find out which emails are registered.
     */
    @Transactional
    public void resend(String identifier) {
        Optional<User> user = userService.findByIdentifier(identifier);
        if (user.isEmpty() || user.get().isEmailVerified()) {
            return;
        }
        Optional<EmailVerification> row = codes.findById(user.get().getId());
        if (row.isPresent() && !row.get().canResend(Instant.now())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Please wait",
                    "You can ask for a new code once a minute.") { };
        }
        sendCode(user.get());
    }

    /**
     * Checks the code. noRollbackFor keeps the failed-attempt count even though we throw,
     * otherwise someone could guess forever.
     */
    @Transactional(noRollbackFor = IncorrectCodeException.class)
    public User verify(String identifier, String code) {
        User user = userService.findByIdentifier(identifier)
                .orElseThrow(() -> new InvalidRequestException("Code expired or invalid. Request a new one."));
        if (user.isEmailVerified()) {
            return user;
        }
        EmailVerification row = codes.findById(user.getId())
                .orElseThrow(() -> new InvalidRequestException("Code expired or invalid. Request a new one."));
        if (row.isExpired(Instant.now()) || row.attemptsExhausted()) {
            throw new InvalidRequestException("Code expired or invalid. Request a new one.");
        }
        if (code == null || !code.matches("\\d{6}") || !encoder.matches(code, row.getCodeHash())) {
            throw new IncorrectCodeException(row.registerFailure());
        }
        User managed = users.findById(user.getId()).orElseThrow();
        managed.markEmailVerified();
        codes.delete(row);
        return managed;
    }

    private static String text(String name, String code) {
        return "Hi " + name + ",\n\nYour MiniPay verification code is " + code
                + ".\nIt expires in 10 minutes. Never share it with anyone, not even MiniPay staff.\n";
    }

    private static String html(String name, String code) {
        String safeName = name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return """
                <div style="font-family:Arial,sans-serif;max-width:440px;margin:auto;padding:24px;background:#f1f3ec;border-radius:20px">
                  <div style="font-weight:800;font-size:18px;margin-bottom:16px">MiniPay</div>
                  <p style="margin:0 0 12px">Hi %s, here is your verification code:</p>
                  <div style="font-size:34px;font-weight:800;letter-spacing:8px;background:#121411;color:#c6f16b;
                              border-radius:16px;padding:18px;text-align:center">%s</div>
                  <p style="color:#6c7266;font-size:13px;margin:14px 0 0">It expires in 10 minutes.
                     Never share it with anyone, not even MiniPay staff.</p>
                </div>
                """.formatted(safeName, code);
    }
}
