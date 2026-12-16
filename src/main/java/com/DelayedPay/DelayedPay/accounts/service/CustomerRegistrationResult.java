package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.VerificationTier;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CustomerRegistrationResult(
    UUID userId,
    UUID accountId,
    UUID walletId,
    String fullName,
    String mobileNumber,
    String nationalId,
    LocalDate dateOfBirth,
    VerificationTier tier,
    BigDecimal dailyBillLimit,
    Instant createdAt) {}
