package com.minipay.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test (no Spring): fee maths and rounding. */
class FeePolicyTest {

    private final FeePolicy fees = new FeePolicy(new BigDecimal("2"), new BigDecimal("2"));

    @Test
    void twoPercentRoundedToWholeUnits() {
        assertThat(fees.collectionFee(new BigDecimal("10000"), "XAF")).isEqualByComparingTo("200");
        assertThat(fees.collectionFee(new BigDecimal("1234"), "XAF")).isEqualByComparingTo("25");   // 24.68 -> 25
        assertThat(fees.collectionFee(new BigDecimal("1225"), "XAF")).isEqualByComparingTo("25");   // 24.5 -> 25 (half up)
        assertThat(fees.payoutFee(new BigDecimal("1055"), "USD")).isEqualByComparingTo("21");     // 21.1 -> 21, never cents
        assertThat(fees.payoutFee(new BigDecimal("10"), "XAF")).isEqualByComparingTo("0");         // 0.2 -> 0: no fee
    }
}
