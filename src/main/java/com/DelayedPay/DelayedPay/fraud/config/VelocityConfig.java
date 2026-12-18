package com.DelayedPay.DelayedPay.fraud.config;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Runtime velocity fraud configuration")
public record VelocityConfig(
    @Schema(
            description = "Maximum attempts allowed within the sliding window",
            example = "5",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int maxAttempts,
    @Schema(
            description = "Sliding window duration in seconds",
            example = "60",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int windowSeconds,
    @Schema(
            description = "Account block duration in minutes",
            example = "10",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int blockMinutes) {}
