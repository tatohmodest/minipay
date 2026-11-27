package com.minipay.exception;

import org.springframework.http.HttpStatus;

public class InvalidRequestException extends ApiException {
    public InvalidRequestException(String detail) {
        super(HttpStatus.BAD_REQUEST, "Invalid request", detail);
    }
}
