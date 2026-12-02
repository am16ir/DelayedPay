package com.DelayedPay.DelayedPay.shared.dto;

import java.math.BigDecimal;

public record PaymentCheckContext(
        String userId,
        String accountId,
        BigDecimal amount,
        String idempotencyKey
) {}