package com.minipay.exception;

import org.springframework.http.HttpStatus;

/** Base class for errors that map to a specific HTTP status and a readable message. */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    protected ApiException(HttpStatus status, String title, String detail) {
        super(detail);
        this.status = status;
        this.title = title;
    }

    public HttpStatus getStatus() { return status; }
    public String getTitle() { return title; }
}
