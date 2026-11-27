package com.minipay;

import com.minipay.mail.EmailSender;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Test double: instead of emailing, remember the last code sent to each address so tests can "read the inbox". */
public class CapturingEmailSender implements EmailSender {

    private static final Pattern CODE = Pattern.compile("code is (\\d{6})");
    private final Map<String, String> lastCode = new ConcurrentHashMap<>();

    @Override
    public void send(String to, String subject, String html, String text) {
        Matcher m = CODE.matcher(text);
        if (m.find()) {
            lastCode.put(to.toLowerCase(), m.group(1));
        }
    }

    public String codeFor(String email) {
        String code = lastCode.get(email.toLowerCase());
        if (code == null) {
            throw new IllegalStateException("No code was emailed to " + email);
        }
        return code;
    }

    @TestConfiguration
    public static class Config {
        @Bean
        @Primary
        CapturingEmailSender capturingEmailSender() {
            return new CapturingEmailSender();
        }
    }
}
