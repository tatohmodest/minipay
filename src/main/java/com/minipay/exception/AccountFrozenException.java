package com.minipay.exception;

import org.springframework.http.HttpStatus;

public class AccountFrozenException extends ApiException {
    public AccountFrozenException(boolean self) {
        super(HttpStatus.FORBIDDEN, "Account frozen", self
                ? "Your account is frozen. Please contact support."
                : "This account can't receive money right now.");
    }
}
