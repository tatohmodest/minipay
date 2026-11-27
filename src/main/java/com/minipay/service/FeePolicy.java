package com.minipay.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

/**
 * MiniPay's pricing, in one place and configurable (application.yml, minipay.fees.*):
 * collection (deposit / top-up) and payout (withdrawal) each cost a percentage; transfers are free.
 */
@Component
public class FeePolicy {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final BigDecimal collectionPercent;
    private final BigDecimal payoutPercent;

    public FeePolicy(@Value("${minipay.fees.collection-percent}") BigDecimal collectionPercent,
                     @Value("${minipay.fees.payout-percent}") BigDecimal payoutPercent) {
        this.collectionPercent = collectionPercent;
        this.payoutPercent = payoutPercent;
    }

    public BigDecimal collectionFee(BigDecimal amount, String currency) {
        return percentOf(amount, collectionPercent, currency);
    }

    public BigDecimal payoutFee(BigDecimal amount, String currency) {
        return percentOf(amount, payoutPercent, currency);
    }

    public BigDecimal collectionPercent() { return collectionPercent; }
    public BigDecimal payoutPercent() { return payoutPercent; }

    /**
     * amount x percent / 100, rounded half-up to what the currency allows (0 decimals for XAF), then
     * stored at 2 decimals. 2% of 10,000 XAF = 200; 2% of 1,234 XAF = 24.68 -> 25.
     */
    static BigDecimal percentOf(BigDecimal amount, BigDecimal percent, String currency) {
        Currency.getInstance(currency);
        // Whole units, like every amount in MiniPay: 2% of 1,234 = 24.68 -> 25.
        return amount.multiply(percent)
                .divide(HUNDRED, Money.ALLOWED_DECIMALS, RoundingMode.HALF_UP)
                .setScale(Money.STORAGE_SCALE, RoundingMode.UNNECESSARY);
    }
}
