package com.minipay.momo;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * PayUnit settings (minipay.payunit.*). With enabled=false the app keeps its simulated top-ups and
 * cash-outs (local development and tests); with enabled=true every deposit and withdrawal is real
 * mobile money and the simulated paths are switched off.
 *
 * @param publicUrl the site's public https address, used to build PayUnit's notify (webhook) and return URLs
 */
@ConfigurationProperties(prefix = "minipay.payunit")
public record PayUnitProperties(
        boolean enabled,
        String baseUrl,
        String apiKey,
        String apiUser,
        String apiPassword,
        String mode,
        String publicUrl) {

    public PayUnitProperties {
        baseUrl = blank(baseUrl) ? "https://gateway.payunit.net" : baseUrl.trim().replaceAll("/+$", "");
        // app.payunit.net is the merchant dashboard, not the API: collections and payouts live on gateway.
        if (!baseUrl.matches("https://[a-z0-9.-]*payunit\\.net") || baseUrl.matches("https://(app|pu)\\.payunit\\.net")) {
            baseUrl = "https://gateway.payunit.net";
        }
        mode = blank(mode) ? "live" : mode.trim();
        publicUrl = blank(publicUrl) ? "http://localhost:3000" : publicUrl.replaceAll("/+$", "");
    }

    public boolean configured() {
        return enabled && !blank(apiKey) && !blank(apiUser) && !blank(apiPassword);
    }

    public String notifyUrl() {
        return publicUrl + "/api/payunit/notify";
    }

    public String returnUrl() {
        return publicUrl + "/wallet";
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** Never print the secrets. */
    @Override
    public String toString() {
        return "PayUnitProperties[enabled=" + enabled + ", baseUrl=" + baseUrl + ", mode=" + mode + "]";
    }
}
