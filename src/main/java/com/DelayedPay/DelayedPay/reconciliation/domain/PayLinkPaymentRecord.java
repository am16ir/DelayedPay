package com.DelayedPay.DelayedPay.reconciliation.domain;

import java.math.BigDecimal;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

public record PayLinkPaymentRecord(
        String paymentReference, String billerCode, PaymentState state, BigDecimal amount) {}
