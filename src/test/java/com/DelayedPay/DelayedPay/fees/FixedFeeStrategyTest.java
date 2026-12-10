
package com.DelayedPay.DelayedPay.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class FixedFeeStrategyTest {

    private final FixedFeeStrategy strategy =
            new FixedFeeStrategy(new BigDecimal("2.50"));

    @Test
    void alwaysChargesTheConfiguredFixedFee() {
        assertEquals(
                new BigDecimal("2.50"),
                strategy.calculateFee(new BigDecimal("100.00"))
        );
    }

    @Test
    void chargesSameFeeRegardlessOfPaymentAmount() {
        assertEquals(
                new BigDecimal("2.50"),
                strategy.calculateFee(new BigDecimal("1000.00"))
        );
    }

    @Test
    void returnsFeeWithTwoDecimalPlaces() {
        assertEquals(
                2,
                strategy.calculateFee(new BigDecimal("50.00")).scale()
        );
    }
}
