package com.minipay.domain;

public enum TransactionType {
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER,
    /** A fee charged on a deposit or withdrawal: user wallet -> REVENUE account. */
    FEE
}
