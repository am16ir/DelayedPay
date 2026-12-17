package com.DelayedPay.DelayedPay.reconciliation.domain;

public enum DiscrepancyType {
    SETTLED_AT_BILLER_FAILED_AT_PAYLINK,
    AMOUNT_MISMATCH,
    MISSING_IN_SETTLEMENT,
    MISSING_IN_PAYLINK
}
