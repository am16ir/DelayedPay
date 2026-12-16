package com.DelayedPay.DelayedPay.fraud.domain;

import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

// DailyLimitCheckTest.java
class DailyLimitCheckTest {

    private PaymentCheckContext ctx(String amount) {
        return new PaymentCheckContext("u1", "a1", new BigDecimal(amount), "key-1");
    }

    private DailyLimitCheck checkWith(String limit, String used) {
        return new DailyLimitCheck(
                new DailyUsageLookup() {
                    public BigDecimal dailyLimit(String accountId) { return new BigDecimal(limit); }
                    public BigDecimal usedToday(String accountId) { return new BigDecimal(used); }
                });
    }

    @Test
    void basicAccountOverDailyLimitIsRejected() { // US-18 example: 4,800 used, 300 more
        assertEquals(
                RejectReason.DAILY_LIMIT_EXCEEDED, checkWith("5000.00", "4800.00").check(ctx("300.00")));
    }

    @Test
    void verifiedAccountOverDailyLimitIsRejected() { // 29,800 used, 500 more
        assertEquals(
                RejectReason.DAILY_LIMIT_EXCEEDED, checkWith("30000.00", "29800.00").check(ctx("500.00")));
    }

    @Test
    void landingExactlyOnTheLimitIsAccepted() {
        assertNull(checkWith("5000.00", "4800.00").check(ctx("200.00")));
    }
}