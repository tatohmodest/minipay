package com.minipay.service;

import com.minipay.exception.InvalidRequestException;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Per-currency transaction limits (application.yml, minipay.limits.per-currency.*).
 * Default for XAF: a single withdrawal must be between 1,000 and 500,000. Deposits have no per-currency
 * limit (only the global minipay.max-transaction-amount safety cap).
 * Limits like these are a regulatory and anti-fraud basic: they cap the damage of a stolen account.
 */
@Component
public class LimitPolicy {

    /** One currency's limits. Null means "no limit". */
    public record CurrencyLimits(BigDecimal withdrawalMin, BigDecimal withdrawalMax) {
    }

    @ConfigurationProperties(prefix = "minipay.limits")
    public record Properties(Map<String, CurrencyLimits> perCurrency) {
        public Properties {
            perCurrency = perCurrency == null ? Map.of() : Map.copyOf(perCurrency);
        }
    }

    @Configuration
    @EnableConfigurationProperties(Properties.class)
    static class Config {
    }

    private final Properties props;

    public LimitPolicy(Properties props) {
        this.props = props;
    }

    public CurrencyLimits of(String currency) {
        return props.perCurrency().getOrDefault(currency, new CurrencyLimits(null, null));
    }

    public Map<String, CurrencyLimits> all() {
        return props.perCurrency();
    }

    public void checkWithdrawal(BigDecimal amount, String currency) {
        BigDecimal min = of(currency).withdrawalMin();
        if (min != null && amount != null && amount.compareTo(min) < 0) {
            throw new InvalidRequestException("The minimum withdrawal is " + min.stripTrailingZeros().toPlainString() + " " + currency);
        }
        BigDecimal max = of(currency).withdrawalMax();
        if (max != null && amount != null && amount.compareTo(max) > 0) {
            throw new InvalidRequestException("The maximum per withdrawal is " + max.stripTrailingZeros().toPlainString() + " " + currency);
        }
    }
}
