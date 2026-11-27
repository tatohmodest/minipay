package com.minipay.mail;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks the email implementation: Resend if an API key is configured, otherwise log to the console. */
@Configuration
public class MailConfig {

    @Bean
    EmailSender emailSender(@Value("${minipay.mail.resend-api-key:}") String apiKey,
                            @Value("${minipay.mail.from}") String from) {
        if (apiKey == null || apiKey.isBlank()) {
            LoggerFactory.getLogger(MailConfig.class).warn("RESEND_API_KEY not set: emails will be printed to the log, not sent");
            return new LogEmailSender();
        }
        return new ResendEmailSender(apiKey, from);
    }
}
