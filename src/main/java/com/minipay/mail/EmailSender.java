package com.minipay.mail;

/** Sends one email. Two implementations: Resend (real email) and a log-only one for local development. */
public interface EmailSender {

    void send(String to, String subject, String html, String text);
}
