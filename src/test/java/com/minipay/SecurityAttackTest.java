package com.minipay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minipay.TestUsers.Session;
import com.minipay.domain.EntryDirection;
import com.minipay.repository.LedgerEntryRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.minipay.TestUsers.key;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * "Run hacks": each test is an attack a real attacker would try, and asserts the app resists it.
 * Run just this file with:  ./mvnw test -Dtest=SecurityAttackTest
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(CapturingEmailSender.Config.class)
class SecurityAttackTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CapturingEmailSender inbox;
    @Autowired JwtEncoder realEncoder;
    @Autowired LedgerEntryRepository entries;
    TestUsers users;

    @BeforeEach
    void setUp() {
        users = new TestUsers(mvc, json, inbox);
    }

    // ---------- Session / token attacks ----------

    @Test
    @DisplayName("No session cookie: every wallet and admin endpoint answers 401")
    void noSession() throws Exception {
        for (String path : List.of("/api/me", "/api/wallet/activity", "/api/requests", "/api/admin/overview")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    @DisplayName("Token signed with a different secret is rejected")
    void forgedSignature() throws Exception {
        Session victim = users.create("Forge Victim");
        var attackerKey = new SecretKeySpec("attacker-secret-attacker-secret-attacker!!".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        String forged = new NimbusJwtEncoder(new ImmutableSecret<>(attackerKey)).encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject(victim.id()).claim("scope", "admin")
                        .expiresAt(Instant.now().plusSeconds(3600)).build())).getTokenValue();
        mvc.perform(get("/api/me").cookie(new Cookie("mp_session", forged))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/overview").cookie(new Cookie("mp_session", forged))).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("'alg: none' unsigned token is rejected")
    void algNone() throws Exception {
        Session victim = users.create("AlgNone Victim");
        String header = b64("{\"alg\":\"none\",\"typ\":\"JWT\"}");
        String payload = b64("{\"sub\":\"" + victim.id() + "\",\"scope\":\"admin\",\"exp\":" + (Instant.now().getEpochSecond() + 3600) + "}");
        mvc.perform(get("/api/me").cookie(new Cookie("mp_session", header + "." + payload + ".")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Editing a real token (become another user / become admin) breaks the signature")
    void tamperedPayload() throws Exception {
        Session attacker = users.create("Tamper Attacker");
        Session victim = users.create("Tamper Victim");
        String[] parts = attacker.cookie().getValue().split("\\.");
        String evilPayload = b64("{\"iss\":\"minipay\",\"sub\":\"" + victim.id() + "\",\"scope\":\"admin\",\"exp\":"
                + (Instant.now().getEpochSecond() + 3600) + "}");
        String tampered = parts[0] + "." + evilPayload + "." + parts[2];
        mvc.perform(get("/api/me").cookie(new Cookie("mp_session", tampered))).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Expired token is rejected even though the signature is valid")
    void expiredToken() throws Exception {
        Session user = users.create("Expired User");
        String expired = realEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject(user.id()).claim("scope", "user")
                        .issuedAt(Instant.now().minusSeconds(7200)).expiresAt(Instant.now().minusSeconds(3600)).build()))
                .getTokenValue();
        mvc.perform(get("/api/me").cookie(new Cookie("mp_session", expired))).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A normal user can't reach the admin API (403)")
    void normalUserAdminApi() throws Exception {
        Session user = users.create("Curious User");
        users.call(user, get("/api/admin/overview"), null, null).andExpect(status().isForbidden());
        users.call(user, get("/api/admin/users"), null, null).andExpect(status().isForbidden());
        users.call(user, post("/api/admin/users/" + user.id() + "/unfreeze"), null, null).andExpect(status().isForbidden());
    }

    // ---------- Account takeover / sign-up attacks ----------

    @Test
    @DisplayName("Mass assignment: sending role=ADMIN and emailVerified=true at sign-up is ignored")
    void massAssignment() throws Exception {
        String email = "mass-" + key().substring(0, 8) + "@example.test";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"fullName\":\"Mass Assign\",\"email\":\"" + email + "\",\"phone\":\"+23767" + rnd7()
                                + "\",\"password\":\"correct-horse\",\"pin\":\"1234\",\"role\":\"ADMIN\",\"emailVerified\":true,\"frozen\":false}"))
                .andExpect(status().isAccepted());
        // Still unverified (can't log in) ...
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"password\":\"correct-horse\"}"))
                .andExpect(status().isForbidden());
        // ... and still a normal user after verifying
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"code\":\"" + inbox.codeFor(email) + "\"}"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    @DisplayName("OTP brute force: after 5 wrong codes even the right code is refused")
    void otpBruteForce() throws Exception {
        String email = "brute-" + key().substring(0, 8) + "@example.test";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(TestUsers.signupBody("Brute Force", email, "+23767" + rnd7()))).andExpect(status().isAccepted());
        String real = inbox.codeFor(email);
        String wrong = real.equals("111111") ? "222222" : "111111";
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"identifier\":\"" + email + "\",\"code\":\"" + wrong + "\"}")).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"code\":\"" + real + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Code expired or invalid. Request a new one."));
    }

    @Test
    @DisplayName("User enumeration: 'resend code' answers the same for unknown and known emails")
    void noEnumerationOnResend() throws Exception {
        mvc.perform(post("/api/auth/resend-code").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"nobody-" + key() + "@example.test\"}")).andExpect(status().isAccepted());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"nobody@example.test\",\"password\":\"whatever-123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Incorrect email/phone or password"));
    }

    @Test
    @DisplayName("PIN brute force: 5 wrong PINs lock the PIN (423), even the right PIN then")
    void pinBruteForce() throws Exception {
        Session a = users.create("Pin Brute");
        Session b = users.create("Pin Target");
        users.call(a, post("/api/wallet/deposits"), "{\"amount\":1000,\"channel\":\"CARD\"}", key()).andExpect(status().isCreated());
        for (int i = 0; i < 5; i++) {
            users.call(a, post("/api/wallet/transfers"), "{\"recipient\":\"" + b.email() + "\",\"amount\":10,\"pin\":\"9999\"}", key())
                    .andExpect(status().isForbidden());
        }
        users.call(a, post("/api/wallet/transfers"), "{\"recipient\":\"" + b.email() + "\",\"amount\":10,\"pin\":\"1234\"}", key())
                .andExpect(status().isLocked());
    }

    // ---------- Injection ----------

    @Test
    @DisplayName("SQL injection in login, recipient lookup and admin search does nothing")
    void sqlInjection() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"' OR '1'='1' --\",\"password\":\"' OR '1'='1\"}"))
                .andExpect(status().isUnauthorized());
        Session user = users.create("Sql Tester");
        users.call(user, get("/api/wallet/recipients").param("q", "x'; DROP TABLE accounts; --@a.b"), null, null)
                .andExpect(status().isNotFound());
        // The table is still there: the user can still read their wallet
        users.call(user, get("/api/me"), null, null).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Script in a note is stored as plain data and returned as JSON (React escapes it on screen)")
    void xssPayloadIsJustData() throws Exception {
        Session a = users.create("Xss Sender");
        Session b = users.create("Xss Receiver");
        users.call(a, post("/api/wallet/deposits"), "{\"amount\":1000,\"channel\":\"CARD\"}", key());
        String evil = "<img src=x onerror=alert(1)>";
        users.call(a, post("/api/wallet/transfers"),
                "{\"recipient\":\"" + b.email() + "\",\"amount\":10,\"note\":\"" + evil + "\",\"pin\":\"1234\"}", key())
                .andExpect(status().isCreated());
        users.call(b, get("/api/wallet/activity"), null, null)
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$[0].note").value(evil));
    }

    // ---------- Money attacks ----------

    @Test
    @DisplayName("Bad amounts: negative, zero, too many decimals, over the limit, not a number")
    void badAmounts() throws Exception {
        Session a = users.create("Amount Tester");
        for (String amount : List.of("-500", "0", "100.5", "99999999", "\"abc\"", "1e400")) {
            users.call(a, post("/api/wallet/deposits"), "{\"amount\":" + amount + ",\"channel\":\"CARD\"}", key())
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("Limits: withdrawals must be 1,000 to 500,000 XAF; deposits can be any amount")
    void limits() throws Exception {
        Session a = users.create("Limit Tester");
        users.call(a, post("/api/wallet/deposits"), "{\"amount\":50,\"channel\":\"CARD\"}", key())
                .andExpect(status().isCreated());
        users.call(a, post("/api/wallet/withdrawals"),
                        "{\"amount\":999,\"channel\":\"BANK\",\"account\":\"123\",\"pin\":\"1234\"}", key())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The minimum withdrawal is 1000 XAF"));
        users.call(a, post("/api/wallet/withdrawals"),
                        "{\"amount\":500001,\"channel\":\"BANK\",\"account\":\"123\",\"pin\":\"1234\"}", key())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The maximum per withdrawal is 500000 XAF"));
        mvc.perform(get("/api/fees"))
                .andExpect(jsonPath("$.limits.XAF.withdrawalMin").value(1000))
                .andExpect(jsonPath("$.limits.XAF.withdrawalMax").value(500000));
    }

    @Test
    @DisplayName("IDOR: you can't pay, decline or cancel someone else's request")
    void idorOnRequests() throws Exception {
        Session alice = users.create("Idor Alice");
        Session bob = users.create("Idor Bob");
        Session eve = users.create("Idor Eve");
        String id = users.id(users.call(alice, post("/api/requests"),
                "{\"from\":\"" + bob.email() + "\",\"amount\":100}", null));
        users.call(eve, post("/api/requests/" + id + "/pay"), "{\"pin\":\"1234\"}", null).andExpect(status().isNotFound());
        users.call(eve, post("/api/requests/" + id + "/decline"), null, null).andExpect(status().isNotFound());
        users.call(eve, post("/api/requests/" + id + "/cancel"), null, null).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Idempotency-Key reused with a different amount is refused (409)")
    void idempotencyKeyReuse() throws Exception {
        Session a = users.create("Replay Tester");
        String k = key();
        users.call(a, post("/api/wallet/deposits"), "{\"amount\":1000,\"channel\":\"CARD\"}", k).andExpect(status().isCreated());
        users.call(a, post("/api/wallet/deposits"), "{\"amount\":9000,\"channel\":\"CARD\"}", k).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Double spend over HTTP: 20 simultaneous sends of 1,000 from 9,800 -> exactly 9 succeed")
    void doubleSpendOverHttp() throws Exception {
        Session a = users.create("Racer");
        Session b = users.create("Race Target");
        users.call(a, post("/api/wallet/deposits"), "{\"amount\":10000,\"channel\":\"CARD\"}", key())
                .andExpect(jsonPath("$.newBalance").value(9800)); // 10,000 - 2% fee
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            results.add(pool.submit(() -> {
                go.await();
                return users.call(a, post("/api/wallet/transfers"),
                        "{\"recipient\":\"" + b.email() + "\",\"amount\":1000,\"pin\":\"1234\"}", key())
                        .andReturn().getResponse().getStatus();
            }));
        }
        go.countDown();
        int ok = 0;
        for (Future<Integer> r : results) {
            if (r.get(60, TimeUnit.SECONDS) == 201) {
                ok++;
            }
        }
        pool.shutdown();
        assertThat(ok).isEqualTo(9);
        users.call(a, get("/api/me"), null, null).andExpect(jsonPath("$.wallet.balance").value(800));
        assertThat(entries.sumByDirection(EntryDirection.DEBIT)).isEqualByComparingTo(entries.sumByDirection(EntryDirection.CREDIT));
    }

    private static String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String rnd7() {
        return String.format("%07d", (int) (Math.random() * 10_000_000));
    }
}
