package com.minipay.web;

import com.minipay.security.CurrentUser;
import com.minipay.service.ResetService;
import com.minipay.service.UserService;
import com.minipay.web.dto.AuthDtos.CodeSent;
import com.minipay.web.dto.AuthDtos.ResetPinRequest;
import com.minipay.web.dto.RequestDtos.PinBody;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * App lock: when the user comes back to the app, it asks for the PIN again. The check happens HERE, on
 * the server, so it shares the 5-wrong-tries lockout with payments (a thief can't guess the PIN on the
 * lock screen any faster than on the payment screen).
 */
@RestController
public class SessionController {

    private final UserService users;
    private final ResetService resets;

    public SessionController(UserService users, ResetService resets) {
        this.users = users;
        this.resets = resets;
    }

    /** Forgot PIN (signed in): emails a code to the account's address. */
    @PostMapping("/api/session/forgot-pin")
    public ResponseEntity<CodeSent> forgotPin(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.accepted().body(new CodeSent(resets.requestPinReset(CurrentUser.id(jwt))));
    }

    /** Code + new PIN: sets the PIN and clears any lockout. */
    @PostMapping("/api/session/reset-pin")
    public ResponseEntity<Void> resetPin(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ResetPinRequest body) {
        resets.resetPin(CurrentUser.id(jwt), body.code(), body.newPin());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/session/unlock")
    public ResponseEntity<Void> unlock(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PinBody body) {
        users.verifyPin(CurrentUser.id(jwt), body.pin());
        return ResponseEntity.noContent().build();
    }
}
