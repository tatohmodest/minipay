package com.minipay.service;

import com.minipay.exception.InvalidRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** The currencies this install handles, read from minipay.currencies in application.yml. */
@Component
public class SupportedCurrencies {

    private final Set<String> codes;

    public SupportedCurrencies(@Value("${minipay.currencies}") List<String> configured) {
        this.codes = configured.stream()
                .map(Money::normalizeCurrency)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public String require(String code) {
        String normalized = Money.normalizeCurrency(code);
        if (!codes.contains(normalized)) {
            throw new InvalidRequestException("Currency " + normalized + " is not supported. Supported: "
                    + String.join(", ", codes));
        }
        return normalized;
    }

    public Set<String> all() {
        return Set.copyOf(codes);
    }

    @Override
    public String toString() {
        return Arrays.toString(codes.toArray());
    }
}
