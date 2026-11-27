package com.minipay.domain;

public enum TransactionType {
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER,
    /** A fee charged on a deposit or withdrawal: user wallet -> REVENUE account. */
    FEE,
    /** Money given back to a wallet when a mobile-money payout definitely failed (saga compensation). */
    REFUND
}
