package com.DelayedPay.DelayedPay.reconciliation.domain;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import java.math.BigDecimal;

public record PayLinkPaymentRecord(
    String paymentReference, String billerCode, PaymentState state, BigDecimal amount) {}
