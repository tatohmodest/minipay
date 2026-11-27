package com.minipay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minipay.TestUsers.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.minipay.TestUsers.key;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End to end over HTTP: sign up with email code, deposit (2% fee), send, request/pay, withdraw (2% fee), admin. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(CapturingEmailSender.Config.class)
class ApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CapturingEmailSender inbox;
    TestUsers users;

    @BeforeEach
    void setUp() {
        users = new TestUsers(mvc, json, inbox);
    }

    @Test
    void signUpRequiresTheEmailedCode() throws Exception {
        String email = "otp-" + key().substring(0, 8) + "@example.test";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(TestUsers.signupBody("Otto Code", email, "+237677" + (100000 + (int) (Math.random() * 899999)))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("VERIFY_EMAIL"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        // Can't sign in before verifying: 403 with where the code went
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"password\":\"correct-horse\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Email not verified"))
                .andExpect(jsonPath("$.maskedEmail").exists());
        // Wrong code, then the right one
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"code\":\"000000\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"code\":\"" + inbox.codeFor(email) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Set-Cookie"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"password\":\"correct-horse\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void depositSendReceiveWithdrawWithFees() throws Exception {
        Session alice = users.create("Alice Ngono");
        Session bob = users.create("Bob Mbarga");

        // Deposit 50,000: 2% collection fee = 1,000, so the wallet ends at 49,000
        users.call(alice, post("/api/wallet/deposits"), "{\"amount\":50000,\"channel\":\"MTN_MOMO\",\"account\":\"677000111\"}", key())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fee").value(1000))
                .andExpect(jsonPath("$.newBalance").value(49000));

        // Send 12,500 to Bob (transfers are free); a retry with the same key doesn't pay twice
        String k = key();
        String send = "{\"recipient\":\"" + bob.phone() + "\",\"amount\":12500,\"note\":\"rent\",\"pin\":\"1234\"}";
        users.call(alice, post("/api/wallet/transfers"), send, k).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fee").value(0));
        users.call(alice, post("/api/wallet/transfers"), send, k)
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.newBalance").value(36500));

        // Bob requests 2,500 from Alice; Alice pays
        String requestId = users.id(users.call(bob, post("/api/requests"),
                "{\"from\":\"" + alice.email() + "\",\"amount\":2500,\"note\":\"taxi\"}", null).andExpect(status().isCreated()));
        users.call(alice, post("/api/requests/" + requestId + "/pay"), "{\"pin\":\"1234\"}", null)
                .andExpect(jsonPath("$.status").value("PAID"));

        // Bob withdraws 5,000: 2% payout fee = 100 on top, so 15,000 - 5,100 = 9,900
        users.call(bob, post("/api/wallet/withdrawals"),
                        "{\"amount\":5000,\"channel\":\"ORANGE_MONEY\",\"account\":\"699000222\",\"pin\":\"1234\"}", key())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fee").value(100))
                .andExpect(jsonPath("$.newBalance").value(9900));
        // Can't withdraw what you can't cover including the fee: 9,900 needs 9,900 + 198
        users.call(bob, post("/api/wallet/withdrawals"),
                        "{\"amount\":9900,\"channel\":\"ORANGE_MONEY\",\"account\":\"699000222\",\"pin\":\"1234\"}", key())
                .andExpect(status().isUnprocessableEntity());

        users.call(alice, get("/api/me"), null, null).andExpect(jsonPath("$.wallet.balance").value(34000));
        users.call(bob, get("/api/wallet/activity"), null, null)
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].kind").value("FEE"))
                .andExpect(jsonPath("$[1].kind").value("WITHDRAWAL"))
                .andExpect(jsonPath("$[3].counterpartyHandle").value(alice.phone()));

        // Statistics: Alice put 50,000 in; out = 1,000 fee + 12,500 + 2,500
        users.call(alice, get("/api/wallet/stats").param("tz", "Africa/Douala"), null, null)
                .andExpect(jsonPath("$.periods.MONTH.in").value(50000))
                .andExpect(jsonPath("$.periods.MONTH.out").value(16000));
        mvc.perform(get("/api/fees")).andExpect(jsonPath("$.collectionPercent").value(2));
    }

    @Test
    void adminCanSeeEverythingAndFreezeAUser() throws Exception {
        Session admin = loginAdmin();
        Session carol = users.create("Carol Admin-Test");
        users.call(carol, post("/api/wallet/deposits"), "{\"amount\":10000,\"channel\":\"CARD\"}", key())
                .andExpect(status().isCreated());

        users.call(admin, get("/api/admin/overview"), null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ledgerBalanced").value(true))
                .andExpect(jsonPath("$.last14Days.length()").value(14));
        users.call(admin, get("/api/admin/users").param("q", "carol"), null, null)
                .andExpect(jsonPath("$[0].fullName").value("Carol Admin-Test"))
                .andExpect(jsonPath("$[0].balance").value(9800));
        users.call(admin, get("/api/admin/transactions").param("type", "FEE"), null, null)
                .andExpect(jsonPath("$[0].type").value("FEE"))
                .andExpect(jsonPath("$[0].to").value("MiniPay fees"));

        // Freeze Carol: she can't move money; unfreeze: she can again
        users.call(admin, post("/api/admin/users/" + carol.id() + "/freeze"), null, null)
                .andExpect(jsonPath("$.frozen").value(true));
        users.call(carol, post("/api/wallet/deposits"), "{\"amount\":1000,\"channel\":\"CARD\"}", key())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Account frozen"));
        users.call(admin, post("/api/admin/users/" + carol.id() + "/unfreeze"), null, null)
                .andExpect(jsonPath("$.frozen").value(false));
        users.call(carol, post("/api/wallet/deposits"), "{\"amount\":1000,\"channel\":\"CARD\"}", key())
                .andExpect(status().isCreated());
    }

    @Test
    void forgotPasswordAndForgotPin() throws Exception {
        Session dan = users.create("Dan Forgetful");
        Session eve = users.create("Eve Payee");

        // Forgot password: code by email -> new password works, old one doesn't
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + dan.email() + "\"}"))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + dan.email() + "\",\"code\":\"" + inbox.codeFor(dan.email())
                                + "\",\"newPassword\":\"brand-new-pass\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + dan.email() + "\",\"password\":\"correct-horse\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + dan.email() + "\",\"password\":\"brand-new-pass\"}"))
                .andExpect(status().isOk());

        // Unknown account: same 202, nothing revealed
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"nobody-" + key() + "@example.test\"}"))
                .andExpect(status().isAccepted());

        // Forgot PIN: lock the PIN with 5 wrong tries, reset it by email code, the new PIN works
        users.call(dan, post("/api/wallet/deposits"), "{\"amount\":5000,\"channel\":\"CARD\"}", key());
        for (int i = 0; i < 5; i++) {
            users.call(dan, post("/api/session/unlock"), "{\"pin\":\"0000\"}", null).andExpect(status().isForbidden());
        }
        users.call(dan, post("/api/session/unlock"), "{\"pin\":\"1234\"}", null).andExpect(status().isLocked());
        users.call(dan, post("/api/session/forgot-pin"), null, null)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.maskedEmail").exists());
        users.call(dan, post("/api/session/reset-pin"),
                        "{\"code\":\"000000\",\"newPin\":\"4321\"}", null)
                .andExpect(status().isBadRequest());
        users.call(dan, post("/api/session/reset-pin"),
                        "{\"code\":\"" + inbox.codeFor(dan.email()) + "\",\"newPin\":\"4321\"}", null)
                .andExpect(status().isNoContent());
        users.call(dan, post("/api/session/unlock"), "{\"pin\":\"4321\"}", null).andExpect(status().isNoContent());
        users.call(dan, post("/api/wallet/transfers"),
                        "{\"recipient\":\"" + eve.email() + "\",\"amount\":100,\"pin\":\"4321\"}", key())
                .andExpect(status().isCreated());
    }

    private Session loginAdmin() throws Exception {
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"admin@example.test\",\"password\":\"admin-password-dev\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn();
        return new Session(res.getResponse().getCookie("mp_session"), "admin@example.test", null, null);
    }
}
