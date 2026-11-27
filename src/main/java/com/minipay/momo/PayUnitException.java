package com.minipay.momo;

/**
 * A PayUnit call failed. {@code unclear} = we don't know whether PayUnit acted on it (timeout, dropped
 * connection, 5xx), so money must be treated as possibly moved: keep the payment pending and check again,
 * never refund on an unclear error.
 */
public class PayUnitException extends RuntimeException {

    private final boolean unclear;

    public PayUnitException(String message, boolean unclear, Throwable cause) {
        super(message, cause);
        this.unclear = unclear;
    }

    public boolean unclear() {
        return unclear;
    }
}
