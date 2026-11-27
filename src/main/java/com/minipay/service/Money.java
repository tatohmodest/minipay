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
 * - MiniPay only uses WHOLE amounts (no decimals, in every currency): 1500 XAF yes, 1500.5 no.
 *   Fees are rounded to whole units too, so a wallet never holds a fraction.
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

    /** Whole units only: no decimals in any currency. */
    public static final int ALLOWED_DECIMALS = 0;

    /**
     * Checks the amount is positive and a whole number, then returns it at the storage scale.
     * 1500 is fine; 1500.5 and 10.99 are rejected.
     */
    public static BigDecimal validAmount(BigDecimal amount, String currency) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidRequestException("amount must be greater than zero");
        }
        Currency.getInstance(currency);   // unknown currency -> error
        if (amount.stripTrailingZeros().scale() > ALLOWED_DECIMALS) {
            throw new InvalidRequestException("Amounts must be whole numbers, without decimals");
        }
        // Safe: we just checked no precision is lost, so UNNECESSARY would never throw here.
        return amount.setScale(STORAGE_SCALE, RoundingMode.UNNECESSARY);
    }

    /** Canonical text form used for hashing: "10", "10.0" and "10.00" all become "10". */
    public static String canonical(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
