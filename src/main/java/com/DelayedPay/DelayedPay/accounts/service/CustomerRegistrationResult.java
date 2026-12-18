package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.VerificationTier;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Registered customer profile and wallet identifiers")
public record CustomerRegistrationResult(
    @Schema(
            description = "New user ID",
            example = "11111111-1111-1111-1111-111111111111",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID userId,
    @Schema(
            description = "New EGP financial account ID",
            example = "22222222-2222-2222-2222-222222222222",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID accountId,
    @Schema(
            description = "New customer wallet ID",
            example = "33333333-3333-3333-3333-333333333333",
            requiredMode = Schema.RequiredMode.REQUIRED)
        UUID walletId,
    @Schema(
            description = "Customer full name",
            example = "Ahmed Ali",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String fullName,
    @Schema(
            description = "11-digit Egyptian mobile number",
            example = "01012345678",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String mobileNumber,
    @Schema(
            description = "14-digit Egyptian national ID",
            example = "30001010100010",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String nationalId,
    @Schema(
            description = "Date of birth parsed from the national ID",
            example = "2000-01-01",
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDate dateOfBirth,
    @Schema(
            description = "Initial verification tier",
            example = "BASIC",
            requiredMode = Schema.RequiredMode.REQUIRED)
        VerificationTier tier,
    @Schema(
            description = "Daily bill limit in EGP",
            example = "5000.00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal dailyBillLimit,
    @Schema(
            description = "Registration timestamp",
            example = "2026-12-18T12:00:00Z",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {}
