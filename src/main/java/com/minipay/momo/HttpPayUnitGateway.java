package com.minipay.momo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * PayUnit over HTTP, following developer.payunit.net (the same calls LBPay makes through PayUnit's Node SDK):
 * <ul>
 *   <li>Collection: POST /api/gateway/initialize, then POST /api/gateway/makepayment (phone prompt),
 *       status GET /api/gateway/paymentstatus/{transaction_id}</li>
 *   <li>Payout: POST /api/gateway/deposit (returns pay_token), POST /api/gateway/deposit/confirm,
 *       status GET /api/gateway/deposit/deposit_status/{pay_token}</li>
 * </ul>
 * Every request carries Basic auth (api user:password), the x-api-key header and the mode (live/test).
 */
public class HttpPayUnitGateway implements PayUnitGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpPayUnitGateway.class);

    private static final Set<String> SUCCESS = Set.of("SUCCESS", "SUCCESSFUL", "SUCCESSFULL", "PAID", "CONFIRMED",
            "APPROVED", "COMPLETED");
    private static final Set<String> FAILED = Set.of("FAILED", "FAILURE", "CANCELLED", "CANCELED", "ERROR", "REJECTED",
            "DECLINED", "EXPIRED");

    private final RestClient http;
    private final PayUnitProperties props;

    public HttpPayUnitGateway(PayUnitProperties props) {
        this.props = props;
        String basic = Base64.getEncoder().encodeToString(
                (props.apiUser() + ":" + props.apiPassword()).getBytes(StandardCharsets.UTF_8));
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(45));
        this.http = RestClient.builder()
                .baseUrl(props.baseUrl() + "/api")
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + basic)
                .defaultHeader("x-api-key", props.apiKey())
                .defaultHeader("mode", props.mode())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @Override
    public Reply collect(String reference, BigDecimal amount, String currency, String gateway, String msisdn) {
        Map<String, Object> init = new LinkedHashMap<>();
        init.put("total_amount", whole(amount));
        init.put("currency", currency);
        init.put("transaction_id", reference);
        init.put("return_url", props.returnUrl());
        init.put("notify_url", props.notifyUrl());
        init.put("payment_country", "CM");
        init.put("pay_with", gateway);
        Map<String, Object> initBody = body(post("/gateway/initialize", init));
        String transactionId = text(initBody, "transaction_id", reference);

        Map<String, Object> pay = new LinkedHashMap<>();
        pay.put("transaction_id", transactionId);
        pay.put("amount", whole(amount));
        pay.put("currency", currency);
        pay.put("gateway", gateway);
        pay.put("phone_number", msisdn);
        pay.put("return_url", props.returnUrl());
        pay.put("notify_url", props.notifyUrl());
        Map<String, Object> paid = body(post("/gateway/makepayment", pay));
        Outcome outcome = outcome(status(paid));
        // Right after the prompt is sent, anything but a clear failure means "waiting for the customer".
        return new Reply(outcome == Outcome.FAILED ? Outcome.FAILED : outcome, null, message(paid));
    }

    @Override
    public Reply collectionStatus(String reference) {
        Map<String, Object> b = body(get("/gateway/paymentstatus/" + reference));
        return new Reply(outcome(status(b)), null, message(b));
    }

    @Override
    public Reply createPayout(String reference, BigDecimal amount, String currency, String gateway,
                              String accountNumber, String beneficiaryName) {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("destination_currency", currency);
        req.put("debit_currency", currency);
        req.put("account_number", accountNumber);
        req.put("amount", whole(amount));
        req.put("beneficiary_name", beneficiaryName);
        req.put("deposit_type", "MOBILE_MONEY");
        req.put("transaction_id", reference);
        req.put("country", "CM");
        req.put("account_bank", gateway);
        Map<String, Object> b = body(post("/gateway/deposit", req));
        String token = text(b, "pay_token", text(b, "payToken", text(b, "deposit_reference_token", "")));
        if (token.isBlank()) {
            // PayUnit answered but registered nothing we can confirm: the payout was not created.
            return new Reply(Outcome.FAILED, null, message(b));
        }
        return new Reply(Outcome.PENDING, token, message(b));
    }

    @Override
    public Reply confirmPayout(String payToken, String note) {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("pay_token", payToken);
        req.put("deposit_message", note);
        req.put("deposit_note", note);
        req.put("notify_url", props.notifyUrl());
        Map<String, Object> b = body(post("/gateway/deposit/confirm", req));
        boolean needsApproval = Boolean.TRUE.equals(b.get("is_approval_required")) && !Boolean.TRUE.equals(b.get("is_approved"));
        Outcome outcome = needsApproval ? Outcome.PENDING : outcome(status(b));
        return new Reply(outcome, payToken, message(b));
    }

    @Override
    public Reply payoutStatus(String payTokenOrReference) {
        Map<String, Object> b = body(get("/gateway/deposit/deposit_status/" + payTokenOrReference));
        return new Reply(outcome(status(b)), text(b, "pay_token", payTokenOrReference), message(b));
    }

    // ---- HTTP plumbing ----

    private Map<String, Object> post(String path, Map<String, Object> payload) {
        return call(() -> http.post().uri(path).body(payload).retrieve().body(Map.class), path);
    }

    private Map<String, Object> get(String path) {
        return call(() -> http.get().uri(path).retrieve().body(Map.class), path);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(java.util.function.Supplier<Map> request, String path) {
        try {
            Map<String, Object> response = request.get();
            return response == null ? Map.of() : response;
        } catch (RestClientResponseException e) {
            String detail = e.getResponseBodyAsString();
            log.warn("PayUnit {} answered {}: {}", path, e.getStatusCode().value(), shorten(detail));
            // 4xx = PayUnit refused the request (nothing happened). 5xx = it may have half-processed it.
            boolean unclear = e.getStatusCode().is5xxServerError();
            throw new PayUnitException(extractMessage(detail, "The mobile money provider refused the request."),
                    unclear, e);
        } catch (ResourceAccessException e) {
            log.warn("PayUnit {} unreachable or timed out: {}", path, e.getMessage());
            throw new PayUnitException("The mobile money provider is slow to answer.", true, e);
        }
    }

    /** PayUnit wraps the useful part in "data"; merge it over the top level so either shape works. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> body(Map<String, Object> response) {
        Map<String, Object> merged = new LinkedHashMap<>(response);
        Object data = response.get("data");
        if (data instanceof Map<?, ?> nested) {
            merged.putAll((Map<String, Object>) nested);
        }
        if ("FAILED".equalsIgnoreCase(String.valueOf(response.get("status"))) && !merged.containsKey("transaction_status")
                && !merged.containsKey("payment_status")) {
            merged.put("payment_status", "FAILED");
        }
        return merged;
    }

    static String status(Map<String, Object> b) {
        for (String key : new String[]{"transaction_status", "payment_status", "deposit_status", "status"}) {
            Object v = b.get(key);
            if (v != null && !String.valueOf(v).isBlank()) {
                return String.valueOf(v);
            }
        }
        return "";
    }

    static Outcome outcome(String raw) {
        String v = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (SUCCESS.contains(v)) {
            return Outcome.SUCCESS;
        }
        if (FAILED.contains(v)) {
            return Outcome.FAILED;
        }
        return Outcome.PENDING;
    }

    private static String message(Map<String, Object> b) {
        String m = text(b, "system_note", text(b, "message", ""));
        return m.isBlank() ? null : shorten(m);
    }

    private static String text(Map<String, Object> b, String key, String fallback) {
        Object v = b.get(key);
        return v == null || String.valueOf(v).isBlank() ? fallback : String.valueOf(v).trim();
    }

    private static long whole(BigDecimal amount) {
        return amount.setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static String extractMessage(String json, String fallback) {
        if (json == null) {
            return fallback;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"message\"\\s*:\\s*\"([^\"]{1,200})\"").matcher(json);
        return m.find() ? m.group(1) : fallback;
    }

    private static String shorten(String s) {
        return s == null ? "" : (s.length() > 280 ? s.substring(0, 280) : s);
    }
}
