package com.minipay.security;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The session token travels in an HttpOnly cookie, not in localStorage:
 * - HttpOnly: page JavaScript cannot read it, so an XSS bug cannot steal the session.
 * - SameSite=Strict: the browser never sends it on requests started by another site (blocks CSRF).
 * - Secure (in production): only sent over HTTPS.
 */
@Component
public class SessionCookies {

    public static final String NAME = "mp_session";

    private final SessionProperties props;

    public SessionCookies(SessionProperties props) {
        this.props = props;
    }

    public ResponseCookie create(String token) {
        return base(token).maxAge(props.ttl()).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(props.secureCookie())
                .sameSite("Strict")
                .path("/");
    }
}
