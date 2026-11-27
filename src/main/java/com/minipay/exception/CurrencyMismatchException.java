package com.minipay.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

public class CurrencyMismatchException extends ApiException {
    public CurrencyMismatchException(UUID accountId, String accountCurrency, String requested) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "Currency mismatch",
                "Account " + accountId + " holds " + accountCurrency + ", not " + requested);
    }
}
