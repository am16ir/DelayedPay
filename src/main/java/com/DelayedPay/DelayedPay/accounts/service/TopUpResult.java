package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.TopUpChannel;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TopUpResult(
    UUID transactionId,
    UUID accountId,
    TopUpChannel channel,
    BigDecimal principalAmount,
    BigDecimal feeAmount,
    BigDecimal totalAmount,
    TransactionStatus status,
    BigDecimal availableBalance,
    BigDecimal heldBalance,
    Instant createdAt,
    boolean idempotentReplay) {}
