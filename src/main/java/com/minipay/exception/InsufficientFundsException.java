package com.minipay.exception;

import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.UUID;

public class InsufficientFundsException extends ApiException {
    public InsufficientFundsException(UUID accountId, BigDecimal balance, BigDecimal requested) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient funds",
                "Account " + accountId + " has " + balance.toPlainString()
                        + " but " + requested.toPlainString() + " was requested");
    }
}
