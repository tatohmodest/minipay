package com.minipay.exception;

import org.springframework.http.HttpStatus;

public class IncorrectPinException extends ApiException {
    public IncorrectPinException(int attemptsLeft) {
        super(HttpStatus.FORBIDDEN, "Incorrect PIN",
                attemptsLeft > 0
                        ? "Incorrect PIN. " + attemptsLeft + " attempt" + (attemptsLeft == 1 ? "" : "s") + " left."
                        : "Incorrect PIN. Your PIN is now locked for 15 minutes.");
    }
}
