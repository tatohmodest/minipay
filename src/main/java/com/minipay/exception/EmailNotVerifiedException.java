package com.minipay.exception;

import org.springframework.http.HttpStatus;

/** Login attempt before the email is confirmed. Carries a masked email so the app can say where the code went. */
public class EmailNotVerifiedException extends ApiException {

    private final String maskedEmail;

    public EmailNotVerifiedException(String maskedEmail) {
        super(HttpStatus.FORBIDDEN, "Email not verified",
                "Enter the 6-digit code we sent to " + maskedEmail + " to finish setting up your account.");
        this.maskedEmail = maskedEmail;
    }

    public String getMaskedEmail() { return maskedEmail; }
}
