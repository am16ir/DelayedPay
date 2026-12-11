package com.DelayedPay.DelayedPay.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class CommissionCalculator {

    private final BigDecimal rate;

    public CommissionCalculator(BigDecimal rate) {
        this.rate = rate;
    }

    public BigDecimal calculateCommission(BigDecimal fee) {
        return fee.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }
}