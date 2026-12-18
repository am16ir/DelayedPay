package com.DelayedPay.DelayedPay.billinquiry.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BillInquiryQuote(
    UUID inquiryId,
    UUID userId,
    String billerCode,
    String billerName,
    String billRef,
    String billerReference,
    BigDecimal principalAmount,
    BigDecimal serviceFee,
    BigDecimal totalAmount,
    boolean promoApplied,
    Instant createdAt,
    Instant expiresAt) {}
