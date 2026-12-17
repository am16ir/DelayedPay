package com.DelayedPay.DelayedPay.reconciliation.domain;

import java.math.BigDecimal;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

public record ReconciliationDiscrepancy(
        String paymentReference,
        DiscrepancyType type,
        PaymentState payLinkState,
        BigDecimal payLinkAmount,
        BigDecimal settlementAmount,
        String billerReference) {}
