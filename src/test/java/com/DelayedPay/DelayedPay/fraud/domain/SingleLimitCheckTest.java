package com.DelayedPay.DelayedPay.fraud.domain;// SingleLimitCheckTest.java
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SingleLimitCheckTest {

    private final LimitConfigProvider limits =
            () ->
                    new LimitConfig(
                            new BigDecimal("5.00"),
                            new BigDecimal("10000.00"),
                            new BigDecimal("5000.00"),
                            new BigDecimal("30000.00"),
                            new BigDecimal("30000.00"));

    private final SingleLimitCheck check = new SingleLimitCheck(limits);

    private PaymentCheckContext ctx(String amount) {
        return new PaymentCheckContext("u1", "a1", new BigDecimal(amount), "key-1");
    }

    @Test
    void exactlyMinimumPasses() {
        assertNull(check.check(ctx("5.00")));
    }

    @Test
    void minimumWithDifferentScalePasses() {
        assertNull(check.check(ctx("5.0")));
    }

    @Test
    void belowMinimumIsRejected() {
        assertEquals(RejectReason.BELOW_MIN_AMOUNT, check.check(ctx("4.99")));
    }

    @Test
    void exactlyMaximumPasses() {
        assertNull(check.check(ctx("10000.00")));
    }

    @Test
    void aboveMaximumIsRejected() {
        assertEquals(RejectReason.SINGLE_LIMIT_EXCEEDED, check.check(ctx("10000.01")));
    }
}