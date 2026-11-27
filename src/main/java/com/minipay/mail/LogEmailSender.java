package com.minipay.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Local development: no email provider configured, so print the email to the console instead. */
public class LogEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LogEmailSender.class);

    @Override
    public void send(String to, String subject, String html, String text) {
        log.warn("[DEV EMAIL - not sent; set RESEND_API_KEY to send real email] to={} subject=\"{}\"\n{}", to, subject, text);
    }
}
