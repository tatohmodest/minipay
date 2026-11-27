package com.minipay.mail;

import com.minipay.exception.ApiException;
import org.springframework.http.HttpStatus;

public class EmailDeliveryException extends ApiException {
    public EmailDeliveryException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "Email not sent",
                "We couldn't send the email right now. Please try again in a minute.");
    }
}
