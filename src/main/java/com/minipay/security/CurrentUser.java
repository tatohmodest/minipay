package com.minipay.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** Small helper: the signed-in user's id is the JWT's subject. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static UUID id(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
