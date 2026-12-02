package com.DelayedPay.DelayedPay.shared.events;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentFailedEvent(
        String paymentReference,
        String transactionId,
        String billerCode,
        String customerPhone,
        BigDecimal totalAmount,
        String failureReason,
        Instant occurredAtUtc
) {}