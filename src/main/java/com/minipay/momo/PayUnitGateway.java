package com.minipay.momo;

import java.math.BigDecimal;

/**
 * What MiniPay needs from a mobile-money provider. The real implementation calls PayUnit over HTTP
 * ({@link HttpPayUnitGateway}); tests plug in a fake, so no test ever moves real money.
 */
public interface PayUnitGateway {

    /** PayUnit's answer, reduced to what we act on. */
    enum Outcome { SUCCESS, FAILED, PENDING }

    record Reply(Outcome outcome, String payToken, String message) {
        public static Reply pending(String message) {
            return new Reply(Outcome.PENDING, null, message);
        }
    }

    /** Sends the "approve this payment" prompt to the customer's phone. */
    Reply collect(String reference, BigDecimal amount, String currency, String gateway, String msisdn);

    Reply collectionStatus(String reference);

    /** Step 1 of a payout: PayUnit registers it and returns a pay_token. */
    Reply createPayout(String reference, BigDecimal amount, String currency, String gateway, String accountNumber,
                       String beneficiaryName);

    /** Step 2 of a payout: confirm it, and PayUnit sends the money. */
    Reply confirmPayout(String payToken, String note);

    Reply payoutStatus(String payTokenOrReference);
}
