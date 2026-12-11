package com.DelayedPay.DelayedPay.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CommissionCalculatorTest {

    private final CommissionCalculator calculator = new CommissionCalculator(new BigDecimal("0.40"));

    @Test
    void agentEarnsFortyPercentOfFee() {
        assertEquals(new BigDecimal("1.00"), calculator.calculateCommission(new BigDecimal("2.50")));
    }

    @Test
    void commissionIsRoundedToTwoDecimals() {

        assertEquals(new BigDecimal("0.60"), calculator.calculateCommission(new BigDecimal("1.51")));
    }

    @Test
    void noFeeMeansNoCommission() {

        assertEquals(new BigDecimal("0.00"), calculator.calculateCommission(new BigDecimal("0.00")));
    }
}