package com.DelayedPay.DelayedPay.fees;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FeeConfig(
        BigDecimal fixedFee,
        BigDecimal percentageRate,
        BigDecimal minPercentageFee,
        BigDecimal tierThreshold,
        BigDecimal lowTierFee,
        BigDecimal highTierFee,
        String promoBillerCode, // null = no promo
        LocalDate promoStart, // null = no promo
        LocalDate promoEnd, // null = no promo
        BigDecimal commissionRate) {}