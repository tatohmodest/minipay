package com.minipay.domain;

/**
 * Where money comes from on a deposit or goes to on a withdrawal. In this demo they are simulated:
 * a real system would call the provider's API (e.g. MTN MoMo, Orange Money) and wait for its webhook.
 */
public enum Channel {
    MTN_MOMO("MTN Mobile Money"),
    ORANGE_MONEY("Orange Money"),
    CARD("Bank card"),
    BANK("Bank account");

    private final String label;

    Channel(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
