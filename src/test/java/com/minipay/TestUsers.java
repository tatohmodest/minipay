package com.minipay;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Helpers shared by the HTTP tests: sign up + verify email, and authenticated calls. */
public final class TestUsers {

    private static final AtomicInteger SEQ = new AtomicInteger();

    public record Session(Cookie cookie, String email, String phone, String id) {
    }

    private final MockMvc mvc;
    private final ObjectMapper json;
    private final CapturingEmailSender inbox;

    public TestUsers(MockMvc mvc, ObjectMapper json, CapturingEmailSender inbox) {
        this.mvc = mvc;
        this.json = json;
        this.inbox = inbox;
    }

    /** Signs up, reads the emailed code, verifies it, and returns the signed-in session. */
    public Session create(String name) throws Exception {
        int n = SEQ.incrementAndGet();
        String email = "user" + n + "-" + UUID.randomUUID().toString().substring(0, 6) + "@example.test";
        String phone = "+2376" + String.format("%08d", Math.abs(UUID.randomUUID().hashCode()) % 100_000_000);
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(signupBody(name, email, phone)))
                .andExpect(status().isAccepted());
        var result = mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"code\":\"" + inbox.codeFor(email) + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("mp_session");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        String id = json.readTree(result.getResponse().getContentAsString()).get("id").asText();
        return new Session(cookie, email, phone, id);
    }

    public static String signupBody(String name, String email, String phone) {
        return "{\"fullName\":\"" + name + "\",\"email\":\"" + email + "\",\"phone\":\"" + phone
                + "\",\"password\":\"correct-horse\",\"pin\":\"1234\",\"currency\":\"XAF\"}";
    }

    public ResultActions call(Session s, MockHttpServletRequestBuilder req, String body, String idempotencyKey) throws Exception {
        if (s != null) {
            req.cookie(s.cookie());
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        if (idempotencyKey != null) {
            req.header("Idempotency-Key", idempotencyKey);
        }
        return mvc.perform(req);
    }

    public String id(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    public static String key() {
        return UUID.randomUUID().toString();
    }
}
