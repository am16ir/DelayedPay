package com.DelayedPay.DelayedPay.shared.errors;

public enum RejectReason {
    ACCOUNT_BLOCKED,
    VELOCITY_LIMIT_EXCEEDED,
    BELOW_MIN_AMOUNT,
    SINGLE_LIMIT_EXCEEDED,
    DAILY_LIMIT_EXCEEDED,
    INSUFFICIENT_BALANCE
}