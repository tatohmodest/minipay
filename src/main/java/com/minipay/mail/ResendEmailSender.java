package com.minipay.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

/**
 * Sends email through Resend's HTTP API (https://resend.com/docs/api-reference/emails/send-email).
 * The API key comes from the RESEND_API_KEY environment variable, never from the code.
 */
public class ResendEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(ResendEmailSender.class);

    private final RestClient http;
    private final String from;

    public ResendEmailSender(String apiKey, String from) {
        this.from = from;
        this.http = RestClient.builder()
                .baseUrl("https://api.resend.com")
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
    }

    @Override
    public void send(String to, String subject, String html, String text) {
        try {
            http.post().uri("/emails")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("from", from, "to", List.of(to), "subject", subject, "html", html, "text", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            // Never log the code or the API key; the user can ask for a new code.
            log.error("Resend failed to send \"{}\" to {}: {}", subject, to, e.getMessage());
            throw new EmailDeliveryException();
        }
    }
}
