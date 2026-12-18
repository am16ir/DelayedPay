package com.DelayedPay.DelayedPay.fees.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Runtime fee, promotional, and commission configuration")
public record FeeConfig(
    @Schema(
            description = "Fixed fee per bill in EGP",
            example = "2.50",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal fixedFee,
    @Schema(
            description = "Percentage fee rate as a fraction between 0 and 1",
            example = "0.015",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal percentageRate,
    @Schema(
            description = "Minimum percentage fee in EGP",
            example = "1.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal minPercentageFee,
    @Schema(
            description = "Amount threshold in EGP between low and high tier fees",
            example = "100.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal tierThreshold,
    @Schema(
            description = "Tiered fee below the threshold in EGP",
            example = "3.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal lowTierFee,
    @Schema(
            description = "Tiered fee at or above the threshold in EGP",
            example = "2.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal highTierFee,
    @Schema(
            description = "Promo biller code; null when no promotion is active",
            example = "ELECTROCO")
        String promoBillerCode,
    @Schema(
            description = "Promotion start date; null when no promotion is active",
            example = "2026-12-01")
        LocalDate promoStart,
    @Schema(
            description = "Promotion end date; null when no promotion is active",
            example = "2026-12-31")
        LocalDate promoEnd,
    @Schema(
            description = "Agent commission rate as a fraction between 0 and 1",
            example = "0.01",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal commissionRate) {}
