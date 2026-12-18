package com.DelayedPay.DelayedPay.fees.domain;

import java.math.BigDecimal;

public record FeeCalculation(BigDecimal fee, boolean promoApplied) {}
