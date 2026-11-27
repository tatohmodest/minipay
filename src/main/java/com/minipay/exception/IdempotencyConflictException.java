package com.minipay.exception;

import org.springframework.http.HttpStatus;

public class IdempotencyConflictException extends ApiException {
    public IdempotencyConflictException(String key) {
        super(HttpStatus.CONFLICT, "Idempotency key reused",
                "Idempotency-Key '" + key + "' was already used for a different request");
    }
}
