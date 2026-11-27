package com.minipay.service;

import com.minipay.exception.InvalidRequestException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;

/**
 * Money rules in one place.
 * - Never use double/float for money: 0.1 + 0.2 != 0.3 in binary floating point. BigDecimal is exact.
 * - Compare BigDecimal with compareTo(), not equals(): new BigDecimal("10.0").equals(new BigDecimal("10.00")) is false.
 * - Each currency has its own number of decimals: XAF has 0, USD and EUR have 2.
 */
public final class Money {

    /** Every amount is stored with 2 decimals (the database column is NUMERIC(19,2)). */
    public static final int STORAGE_SCALE = 2;

    private Money() {
    }

    public static String normalizeCurrency(String code) {
        if (code == null || code.isBlank()) {
            throw new InvalidRequestException("currency is required");
        }
        String upper = code.trim().toUpperCase(Locale.ROOT);
        try {
            return Currency.getInstance(upper).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("Unknown currency code: " + code);
        }
    }

    /**
     * Checks the amount is positive and has no more decimals than the currency allows,
     * then returns it at the storage scale. 1500.5 XAF is rejected; 10.999 USD is rejected.
     */
    public static BigDecimal validAmount(BigDecimal amount, String currency) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidRequestException("amount must be greater than zero");
        }
        int allowed = Currency.getInstance(currency).getDefaultFractionDigits();
        if (amount.stripTrailingZeros().scale() > allowed) {
            throw new InvalidRequestException(currency + " amounts allow at most " + allowed + " decimal places");
        }
        // Safe: we just checked no precision is lost, so UNNECESSARY would never throw here.
        return amount.setScale(STORAGE_SCALE, RoundingMode.UNNECESSARY);
    }

    /** Canonical text form used for hashing: "10", "10.0" and "10.00" all become "10". */
    public static String canonical(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
