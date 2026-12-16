package com.DelayedPay.DelayedPay.fraud.domain;

import java.math.BigDecimal;

public record LimitConfig(
        BigDecimal minSinglePayment,
        BigDecimal maxSinglePayment,
        BigDecimal basicDailyLimit,
        BigDecimal verifiedDailyLimit,
        BigDecimal terminalDailyLimit) {}