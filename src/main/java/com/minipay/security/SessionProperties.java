package com.minipay.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Binds the minipay.session.* block of application.yml to a typed, immutable object. */
@ConfigurationProperties(prefix = "minipay.session")
public record SessionProperties(String secret, Duration ttl, boolean secureCookie) {

    public SessionProperties {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("minipay.session.secret must be at least 32 characters");
        }
    }
}
