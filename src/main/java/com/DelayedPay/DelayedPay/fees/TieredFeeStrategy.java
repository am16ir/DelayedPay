package com.DelayedPay.DelayedPay.fees;

import com.DelayedPay.DelayedPay.shared.interfaces.FeeStrategy;
import java.math.BigDecimal;
import java.math.RoundingMode;

public class TieredFeeStrategy implements FeeStrategy {

    private final BigDecimal threshold;
    private final BigDecimal lowFee;
    private final BigDecimal highFee;

    public TieredFeeStrategy(BigDecimal threshold, BigDecimal lowFee, BigDecimal highFee) {
        this.threshold = threshold;
        this.lowFee = lowFee;
        this.highFee = highFee;
    }

    @Override
    public BigDecimal calculateFee(BigDecimal amount) {
        BigDecimal fee = amount.compareTo(threshold) <= 0 ? lowFee : highFee;
        return fee.setScale(2, RoundingMode.HALF_UP);
    }
}