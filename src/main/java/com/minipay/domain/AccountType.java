package com.minipay.domain;

public enum AccountType {
    /** A customer wallet. Can never go below zero. */
    USER,
    /** The system's side of money entering or leaving (one per currency). May go negative. */
    SETTLEMENT,
    /** Where MiniPay's fees accumulate (one per currency): the company's earnings. */
    REVENUE
}
