package com.minipay.web;

import com.minipay.domain.User;
import com.minipay.exception.UnauthorizedException;
import com.minipay.security.CurrentUser;
import com.minipay.security.SessionCookies;
import com.minipay.security.TokenService;
import com.minipay.service.AccountService;
import com.minipay.service.FeePolicy;
import com.minipay.service.LimitPolicy;
import com.minipay.service.ResetService;
import com.minipay.service.UserService;
import com.minipay.service.VerificationService;
import com.minipay.web.dto.AuthDtos.LoginRequest;
import com.minipay.web.dto.AuthDtos.MeResponse;
import com.minipay.web.dto.AuthDtos.ResendRequest;
import com.minipay.web.dto.AuthDtos.ResetPasswordRequest;
import com.minipay.web.dto.AuthDtos.SignupRequest;
import com.minipay.web.dto.AuthDtos.SignupResponse;
import com.minipay.web.dto.AuthDtos.VerifyRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;

@RestController
public class AuthController {

    private final UserService users;
    private final VerificationService verification;
    private final AccountService accounts;
    private final TokenService tokens;
    private final SessionCookies cookies;
    private final FeePolicy fees;
    private final LimitPolicy limits;
    private final ResetService resets;
    private final com.minipay.momo.PayUnitProperties payunit;

    public AuthController(UserService users, VerificationService verification, AccountService accounts,
                          TokenService tokens, SessionCookies cookies, FeePolicy fees, LimitPolicy limits,
                          ResetService resets, com.minipay.momo.PayUnitProperties payunit) {
        this.payunit = payunit;
        this.limits = limits;
        this.resets = resets;
        this.users = users;
        this.verification = verification;
        this.accounts = accounts;
        this.tokens = tokens;
        this.cookies = cookies;
        this.fees = fees;
    }

    /** Creates the account and emails a 6-digit code. No session yet: the email must be confirmed first. */
    @PostMapping("/api/auth/signup")
    public ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest r) {
        User user = users.signUp(r.fullName(), r.email(), r.phone(), r.password(), r.pin(), r.currency());
        verification.sendCode(user);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new SignupResponse("VERIFY_EMAIL", UserService.maskEmail(user.getEmail())));
    }

    /** Correct code -> email confirmed and the user is signed in. */
    @PostMapping("/api/auth/verify-email")
    public ResponseEntity<MeResponse> verify(@Valid @RequestBody VerifyRequest r) {
        return withSession(HttpStatus.OK, verification.verify(r.identifier(), r.code()));
    }

    /** Always 202, whether or not the account exists, so it can't be used to discover emails. */
    @PostMapping("/api/auth/resend-code")
    public ResponseEntity<Void> resend(@Valid @RequestBody ResendRequest r) {
        verification.resend(r.identifier());
        return ResponseEntity.accepted().build();
    }

    /** "Forgot password": always 202, whether or not the account exists. */
    @PostMapping("/api/auth/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ResendRequest r) {
        resets.requestPasswordReset(r.identifier());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/api/auth/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest r) {
        resets.resetPassword(r.identifier(), r.code(), r.newPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/auth/login")
    public ResponseEntity<MeResponse> login(@Valid @RequestBody LoginRequest r) {
        return withSession(HttpStatus.OK, users.authenticate(r.identifier(), r.password()));
    }

    @PostMapping("/api/auth/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookies.clear().toString()).build();
    }

    @GetMapping("/api/me")
    public MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        // A validly signed token for a user that no longer exists = no session (401), not "not found".
        User user = users.findById(CurrentUser.id(jwt))
                .orElseThrow(() -> new UnauthorizedException("Your session has ended. Please sign in again."));
        return MeResponse.from(user, accounts.walletOf(user.getId()));
    }

    /** Public pricing and limits, so the app (and the landing page) can show fees before you pay. */
    @GetMapping("/api/fees")
    public Map<String, Object> fees() {
        return Map.of("collectionPercent", fees.collectionPercent(), "payoutPercent", fees.payoutPercent(),
                "transferPercent", BigDecimal.ZERO, "limits", limits.all(),
                "mobileMoney", payunit.configured());
    }

    private ResponseEntity<MeResponse> withSession(HttpStatus status, User user) {
        String cookie = cookies.create(tokens.issue(user)).toString();
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookie)
                .body(MeResponse.from(user, accounts.walletOf(user.getId())));
    }
}
