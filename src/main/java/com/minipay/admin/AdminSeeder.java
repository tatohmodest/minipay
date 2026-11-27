package com.minipay.admin;

import com.minipay.domain.User;
import com.minipay.repository.UserRepository;
import com.minipay.service.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Creates the first admin at startup from MINIPAY_ADMIN_EMAIL / MINIPAY_ADMIN_PASSWORD, if no user with
 * that email exists. There is deliberately no "make me admin" API: admins are created by whoever controls
 * the server's configuration. Safe with several pods starting together: the UNIQUE email constraint lets
 * exactly one insert win and the others just log and carry on.
 */
@Component
@Order(2)
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final AccountService accounts;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;

    public AdminSeeder(UserRepository users, AccountService accounts, PasswordEncoder encoder,
                       @Value("${minipay.admin.email:}") String email,
                       @Value("${minipay.admin.password:}") String password) {
        this.users = users;
        this.accounts = accounts;
        this.encoder = encoder;
        this.email = email == null ? "" : email.trim().toLowerCase();
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password == null || password.isBlank()) {
            log.info("No MINIPAY_ADMIN_EMAIL/PASSWORD set: no admin created");
            return;
        }
        if (password.length() < 12 && !email.endsWith(".test")) {
            throw new IllegalStateException("MINIPAY_ADMIN_PASSWORD must be at least 12 characters");
        }
        if (users.existsByEmail(email)) {
            return;
        }
        // Admins don't send money, so their PIN is a random value nobody knows.
        String randomPin = String.format("%04d", new SecureRandom().nextInt(10_000));
        try {
            User admin = users.saveAndFlush(User.admin("MiniPay Admin", email,
                    "+000" + Math.abs(email.hashCode() % 1_000_000_000L), encoder.encode(password), encoder.encode(randomPin)));
            accounts.open(admin.getId(), admin.getFullName(), "XAF");
            log.info("Created admin account {}", email);
        } catch (DataIntegrityViolationException e) {
            log.info("Admin {} was created by another instance at the same time", email);
        }
    }
}
