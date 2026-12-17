package com.DelayedPay.DelayedPay.reconciliation.domain;

import java.math.BigDecimal;

public record SettlementRecord(
    String paymentReference, String billerReference, BigDecimal amount, String status) {}
