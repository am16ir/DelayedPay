package com.DelayedPay.DelayedPay.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

public class PercentageFeeStrategyTest {
    private final PercentageFeeStrategy strategy =
            new PercentageFeeStrategy(
                    new BigDecimal("0.015"),
                    new BigDecimal("1.00"));


    @Test
    void chargesPercentageWhenAboveMinimum() {
        assertEquals(new BigDecimal("3.00"), strategy.calculateFee(new BigDecimal("200.00")));
    }
    @Test
    void chargesMinimumFee() {
        assertEquals(new BigDecimal("1.00"),strategy.calculateFee(new BigDecimal("50.00")));
    }

    @Test
    void roundsHalfUpWhenPercentageHasThreeDecimals() {
        assertEquals(new BigDecimal("1.13"), strategy.calculateFee(new BigDecimal("75.00")));
    }
}
