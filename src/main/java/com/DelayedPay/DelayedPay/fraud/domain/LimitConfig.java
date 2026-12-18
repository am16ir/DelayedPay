package com.DelayedPay.DelayedPay.fraud.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Runtime payment limit configuration")
public record LimitConfig(
    @Schema(
            description = "Minimum single payment amount in EGP",
            example = "5.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal minSinglePayment,
    @Schema(
            description = "Maximum single payment amount in EGP",
            example = "5000.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal maxSinglePayment,
    @Schema(
            description = "Daily bill limit for BASIC customers in EGP",
            example = "5000.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal basicDailyLimit,
    @Schema(
            description = "Daily bill limit for VERIFIED customers in EGP",
            example = "30000.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal verifiedDailyLimit,
    @Schema(
            description = "Daily payment limit for POS terminal accounts in EGP",
            example = "20000.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal terminalDailyLimit) {}
