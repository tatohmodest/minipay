package com.minipay.exception;

import org.springframework.http.HttpStatus;

import java.time.Instant;

public class PinLockedException extends ApiException {
    public PinLockedException(Instant until) {
        super(HttpStatus.LOCKED, "PIN locked",
                "Too many wrong PIN attempts. Try again after " + until + ".");
    }
}
