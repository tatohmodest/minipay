package com.minipay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minipay.TestUsers.Session;
import com.minipay.momo.MomoPaymentRepository;
import com.minipay.momo.PayUnitException;
import com.minipay.momo.PayUnitGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.minipay.TestUsers.key;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real mobile money, end to end over HTTP, against a FAKE PayUnit (no real money ever moves in tests).
 * Checks the saga rules: nothing is credited before PayUnit confirms, a failed payout is refunded
 * (fee included), an unclear payout is never refunded, and callbacks can't settle anything twice.
 */
@SpringBootTest(properties = {
        "minipay.payunit.enabled=true",
        "minipay.payunit.api-key=test-key", "minipay.payunit.api-user=test-user", "minipay.payunit.api-password=test-pass",
        "minipay.payunit.reconcile-ms=3600000"
})
@AutoConfigureMockMvc
@Import({CapturingEmailSender.Config.class, MobileMoneyTest.FakeConfig.class})
class MobileMoneyTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CapturingEmailSender inbox;
    @Autowired FakePayUnit payunit;
    @Autowired MomoPaymentRepository momo;
    TestUsers users;

    @BeforeEach
    void setUp() {
        users = new TestUsers(mvc, json, inbox);
        payunit.reset();
    }

    @Test
    void depositIsCreditedOnlyAfterPayUnitConfirms_andOnlyOnce() throws Exception {
        Session alice = users.create("Alice Momo");
        String id = start(alice, "/api/wallet/momo/deposits", "{\"amount\":10000,\"channel\":\"MTN_MOMO\",\"phone\":\"677000111\"}");
        balanceIs(alice, 0);                                   // prompt sent, nothing credited yet

        payunit.status = PayUnitGateway.Outcome.SUCCESS;       // customer approved on the phone
        notifyFor(id);
        notifyFor(id);                                         // a duplicate callback changes nothing
        mvc.perform(get("/api/wallet/momo/" + id).cookie(alice.cookie()))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.fee").value(200));
        balanceIs(alice, 9800);                                // 10,000 - 2% fee, credited exactly once
    }

    @Test
    void retriedDepositSendsOnePrompt() throws Exception {
        Session bob = users.create("Bob Retry");
        String k = key();
        String body = "{\"amount\":5000,\"channel\":\"MTN_MOMO\",\"phone\":\"677000222\"}";
        String first = users.id(users.call(bob, post("/api/wallet/momo/deposits"), body, k));
        String second = users.id(users.call(bob, post("/api/wallet/momo/deposits"), body, k));
        assertThat(second).isEqualTo(first);
        assertThat(payunit.collects.get()).isEqualTo(1);
    }

    @Test
    void cancelledDepositCreditsNothing() throws Exception {
        Session carol = users.create("Carol Cancel");
        String id = start(carol, "/api/wallet/momo/deposits", "{\"amount\":3000,\"channel\":\"ORANGE_MONEY\",\"phone\":\"699000111\"}");
        payunit.status = PayUnitGateway.Outcome.FAILED;
        notifyFor(id);
        mvc.perform(get("/api/wallet/momo/" + id).cookie(carol.cookie())).andExpect(jsonPath("$.status").value("FAILED"));
        balanceIs(carol, 0);
    }

    @Test
    void wrongNetworkIsRejected() throws Exception {
        Session dan = users.create("Dan Network");
        users.call(dan, post("/api/wallet/momo/deposits"), "{\"amount\":3000,\"channel\":\"MTN_MOMO\",\"phone\":\"699000111\"}", key())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("That number is Orange Money. Choose Orange Money."));
    }

    @Test
    void payoutTakesMoneyAtOnce_andSucceeds() throws Exception {
        Session eve = funded("Eve Payout", 20000);             // wallet 19,600
        payunit.confirm = PayUnitGateway.Outcome.SUCCESS;
        String id = start(eve, "/api/wallet/momo/payouts",
                "{\"amount\":10000,\"channel\":\"MTN_MOMO\",\"phone\":\"677123456\",\"name\":\"Mama\",\"pin\":\"1234\"}");
        mvc.perform(get("/api/wallet/momo/" + id).cookie(eve.cookie())).andExpect(jsonPath("$.status").value("SUCCESS"));
        balanceIs(eve, 9400);                                  // 19,600 - 10,000 - 200 fee
    }

    @Test
    void definitelyFailedPayoutIsRefundedWithTheFee() throws Exception {
        Session fay = funded("Fay Refund", 20000);             // 19,600
        payunit.confirm = PayUnitGateway.Outcome.FAILED;
        payunit.payoutStatus = PayUnitGateway.Outcome.FAILED;  // PayUnit's own lookup agrees: it failed
        String id = start(fay, "/api/wallet/momo/payouts",
                "{\"amount\":10000,\"channel\":\"MTN_MOMO\",\"phone\":\"677123456\",\"pin\":\"1234\"}");
        mvc.perform(get("/api/wallet/momo/" + id).cookie(fay.cookie())).andExpect(jsonPath("$.status").value("FAILED"));
        balanceIs(fay, 19600);                                 // everything back, fee included
        assertThat(momo.findById(UUID.fromString(id)).orElseThrow().getRefundTransactionId()).isNotNull();
    }

    @Test
    void unclearPayoutIsNeverRefundedBlindly() throws Exception {
        Session gus = funded("Gus Timeout", 20000);            // 19,600
        payunit.confirmThrowsUnclear = true;                   // timeout: maybe it went out, maybe not
        String id = start(gus, "/api/wallet/momo/payouts",
                "{\"amount\":10000,\"channel\":\"MTN_MOMO\",\"phone\":\"677123456\",\"pin\":\"1234\"}");
        mvc.perform(get("/api/wallet/momo/" + id).cookie(gus.cookie())).andExpect(jsonPath("$.status").value("PENDING"));
        balanceIs(gus, 9400);                                  // still reserved, NOT refunded

        payunit.payoutStatus = PayUnitGateway.Outcome.SUCCESS; // later, PayUnit says it was delivered
        notifyFor(id);
        mvc.perform(get("/api/wallet/momo/" + id).cookie(gus.cookie())).andExpect(jsonPath("$.status").value("SUCCESS"));
        balanceIs(gus, 9400);
    }

    @Test
    void payoutNeedsThePinAndTheMoney() throws Exception {
        Session hal = funded("Hal Checks", 5000);              // 4,900
        users.call(hal, post("/api/wallet/momo/payouts"),
                        "{\"amount\":2000,\"channel\":\"MTN_MOMO\",\"phone\":\"677123456\",\"pin\":\"9999\"}", key())
                .andExpect(status().isForbidden());        // wrong PIN
        users.call(hal, post("/api/wallet/momo/payouts"),
                        "{\"amount\":4900,\"channel\":\"MTN_MOMO\",\"phone\":\"677123456\",\"pin\":\"1234\"}", key())
                .andExpect(status().isUnprocessableEntity());  // 4,900 + 98 fee > 4,900
        assertThat(payunit.payouts.get()).isZero();            // PayUnit was never asked to send anything
        balanceIs(hal, 4900);
    }

    @Test
    void threeTapsAtTheSameMomentSendTheMoneyOnce() throws Exception {
        Session lea = funded("Lea Taps", 50000);               // 49,000
        payunit.confirm = PayUnitGateway.Outcome.SUCCESS;
        String body = "{\"amount\":10000,\"channel\":\"MTN_MOMO\",\"phone\":\"677555444\",\"pin\":\"1234\"}";

        // Worst case: each tap even carries its own key (e.g. the app was reopened), all at once.
        var pool = java.util.concurrent.Executors.newFixedThreadPool(3);
        var start = new java.util.concurrent.CountDownLatch(1);
        var codes = java.util.Collections.synchronizedList(new java.util.ArrayList<Integer>());
        for (int i = 0; i < 3; i++) {
            pool.submit(() -> {
                start.await();
                codes.add(users.call(lea, post("/api/wallet/momo/payouts"), body, key()).andReturn().getResponse().getStatus());
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

        assertThat(codes).hasSize(3);
        assertThat(codes.stream().filter(c -> c < 300).count()).isEqualTo(1);   // one accepted
        assertThat(codes.stream().filter(c -> c == 409).count()).isEqualTo(2);  // two refused as repeats
        assertThat(payunit.payouts.get()).isEqualTo(1);                          // PayUnit asked once
        balanceIs(lea, 38800);                                                   // 49,000 - 10,000 - 200, once
    }

    @Test
    void sameKeyTappedThreeTimesIsOnePayment() throws Exception {
        Session max = funded("Max Retry", 30000);              // 29,400
        payunit.confirm = PayUnitGateway.Outcome.SUCCESS;
        String k = key();
        String body = "{\"amount\":5000,\"channel\":\"MTN_MOMO\",\"phone\":\"677555333\",\"pin\":\"1234\"}";
        String a = users.id(users.call(max, post("/api/wallet/momo/payouts"), body, k));
        String b = users.id(users.call(max, post("/api/wallet/momo/payouts"), body, k));
        String c = users.id(users.call(max, post("/api/wallet/momo/payouts"), body, k));
        assertThat(b).isEqualTo(a);
        assertThat(c).isEqualTo(a);
        assertThat(payunit.payouts.get()).isEqualTo(1);
        balanceIs(max, 24300);                                 // 29,400 - 5,000 - 100
    }

    @Test
    void decimalsAreRefused() throws Exception {
        Session ned = users.create("Ned Decimal");
        users.call(ned, post("/api/wallet/momo/deposits"), "{\"amount\":1500.5,\"channel\":\"MTN_MOMO\",\"phone\":\"677000444\"}", key())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Amounts must be whole numbers, without decimals"));
    }

    @Test
    void simulatedTopUpIsOffWhenMobileMoneyIsOn() throws Exception {
        Session ivy = users.create("Ivy Sim");
        users.call(ivy, post("/api/wallet/deposits"), "{\"amount\":50000,\"channel\":\"MTN_MOMO\",\"account\":\"677000111\"}", key())
                .andExpect(status().isBadRequest());
        balanceIs(ivy, 0);
        mvc.perform(get("/api/fees")).andExpect(jsonPath("$.mobileMoney").value(true));
    }

    @Test
    void othersCannotSeeMyPayment_andForgedCallbacksMoveNothing() throws Exception {
        Session jo = users.create("Jo Owner");
        Session kim = users.create("Kim Snoop");
        String id = start(jo, "/api/wallet/momo/deposits", "{\"amount\":8000,\"channel\":\"MTN_MOMO\",\"phone\":\"677000333\"}");
        mvc.perform(get("/api/wallet/momo/" + id).cookie(kim.cookie())).andExpect(status().isNotFound());

        // An attacker posts "SUCCESSFUL" to the public callback, but PayUnit itself still says pending.
        String ref = momo.findById(UUID.fromString(id)).orElseThrow().getReference();
        mvc.perform(post("/api/payunit/notify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transaction_id\":\"" + ref + "\",\"transaction_status\":\"SUCCESSFUL\"}"))
                .andExpect(status().isOk());
        balanceIs(jo, 0);
    }

    // ---- helpers ----

    private String start(Session s, String path, String body) throws Exception {
        return users.id(users.call(s, post(path), body, key()));
    }

    private void notifyFor(String id) throws Exception {
        String ref = momo.findById(UUID.fromString(id)).orElseThrow().getReference();
        mvc.perform(post("/api/payunit/notify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data\":{\"transaction_id\":\"" + ref + "\"}}"))
                .andExpect(status().isOk());
    }

    private Session funded(String name, int amount) throws Exception {
        Session s = users.create(name);
        payunit.status = PayUnitGateway.Outcome.SUCCESS;
        String id = start(s, "/api/wallet/momo/deposits", "{\"amount\":" + amount + ",\"channel\":\"MTN_MOMO\",\"phone\":\"677000999\"}");
        notifyFor(id);
        payunit.reset();
        return s;
    }

    private void balanceIs(Session s, int expected) throws Exception {
        mvc.perform(get("/api/me").cookie(s.cookie())).andExpect(jsonPath("$.wallet.balance").value(expected));
    }

    /** A scriptable stand-in for PayUnit. */
    static class FakePayUnit implements PayUnitGateway {
        volatile Outcome status = Outcome.PENDING;          // what collection status lookups answer
        volatile Outcome confirm = Outcome.PENDING;         // what confirming a payout answers
        volatile Outcome payoutStatus = Outcome.PENDING;    // what payout status lookups answer
        volatile boolean confirmThrowsUnclear;
        final AtomicInteger collects = new AtomicInteger();
        final AtomicInteger payouts = new AtomicInteger();

        void reset() {
            status = Outcome.PENDING; confirm = Outcome.PENDING; payoutStatus = Outcome.PENDING;
            confirmThrowsUnclear = false; collects.set(0); payouts.set(0);
        }

        @Override public Reply collect(String r, BigDecimal a, String c, String g, String m) {
            collects.incrementAndGet();
            return Reply.pending(null);
        }
        @Override public Reply collectionStatus(String r) { return new Reply(status, null, null); }
        @Override public Reply createPayout(String r, BigDecimal a, String c, String g, String n, String b) {
            payouts.incrementAndGet();
            return new Reply(Outcome.PENDING, "tok-" + r, null);
        }
        @Override public Reply confirmPayout(String t, String n) {
            if (confirmThrowsUnclear) {
                throw new PayUnitException("timeout", true, null);
            }
            return new Reply(confirm, t, confirm == Outcome.FAILED ? "rejected" : null);
        }
        @Override public Reply payoutStatus(String t) { return new Reply(payoutStatus, t, null); }
    }

    @TestConfiguration
    static class FakeConfig {
        @Bean
        @Primary
        FakePayUnit fakePayUnit() {
            return new FakePayUnit();
        }
    }
}
