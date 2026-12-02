package com.DelayedPay.DelayedPay.shared.events;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentCompletedEvent(
        String paymentReference,
        String transactionId,
        String billerCode,
        String billerReference,
        String customerPhone,
        BigDecimal principalAmount,
        BigDecimal feeAmount,
        BigDecimal totalAmount,
        Instant occurredAtUtc
) {}