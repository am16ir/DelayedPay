package com.DelayedPay.DelayedPay.reconciliation.domain;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import java.math.BigDecimal;

public record ReconciliationDiscrepancy(
    String paymentReference,
    DiscrepancyType type,
    PaymentState payLinkState,
    BigDecimal payLinkAmount,
    BigDecimal settlementAmount,
    String billerReference) {}
