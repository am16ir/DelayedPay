package com.DelayedPay.DelayedPay.shared.dto;

import java.math.BigDecimal;

public record BillerPaymentRequest(
        String paymentReference,
        String billerCode,
        String billRef,
        BigDecimal amount,
        String customerPhone
) {}