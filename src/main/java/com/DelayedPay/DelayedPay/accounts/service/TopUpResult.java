package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.TopUpChannel;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Result of a wallet top-up request")
public record TopUpResult(
    @Schema(
            description = "Top-up transaction ID",
            example = "11111111-1111-1111-1111-111111111111",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID transactionId,
    @Schema(
            description = "Credited wallet account ID",
            example = "22222222-2222-2222-2222-222222222222",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID accountId,
    @Schema(
            description = "Top-up channel",
            example = "SIMULATED_CARD",
            requiredMode = Schema.RequiredMode.REQUIRED)
        TopUpChannel channel,
    @Schema(
            description = "Top-up principal amount in EGP",
            example = "100.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal principalAmount,
    @Schema(
            description = "Top-up fee amount in EGP",
            example = "0.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal feeAmount,
    @Schema(
            description = "Total top-up amount in EGP",
            example = "100.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal totalAmount,
    @Schema(
            description = "Transaction status",
            example = "COMPLETED",
            requiredMode = Schema.RequiredMode.REQUIRED)
        TransactionStatus status,
    @Schema(
            description = "Wallet available balance after the top-up in EGP",
            example = "100.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal availableBalance,
    @Schema(
            description = "Wallet held balance after the top-up in EGP",
            example = "0.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal heldBalance,
    @Schema(
            description = "Top-up timestamp",
            example = "2026-12-18T12:00:00Z",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
    @Schema(
            description = "Whether this response is a replay of an existing idempotency key",
            example = "false",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean idempotentReplay) {}
