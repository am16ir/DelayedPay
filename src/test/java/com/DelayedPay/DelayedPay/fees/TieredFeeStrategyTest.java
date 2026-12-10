package com.DelayedPay.DelayedPay.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TieredFeeStrategyTest {

    private final TieredFeeStrategy strategy =
            new TieredFeeStrategy(
                    new BigDecimal("200.00"), // threshold
                    new BigDecimal("2.00"),   // fee up to and including the threshold
                    new BigDecimal("4.00"));  // fee above the threshold

    @Test
    void chargesLowFeeWhenAmountEqualsThreshold() {
        assertEquals(new BigDecimal("2.00"), strategy.calculateFee(new BigDecimal("200.00")));
    }

    @Test
    void chargesHighFeeWhenAmountIsJustAboveThreshold() {
        assertEquals(new BigDecimal("4.00"), strategy.calculateFee(new BigDecimal("200.01")));
    }
}