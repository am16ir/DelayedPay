package com.DelayedPay.DelayedPay.fraud.domain;

import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

// AccountStatusCheckTest.java
class AccountStatusCheckTest {
    private final PaymentCheckContext ctx =
            new PaymentCheckContext("u1", "a1", new BigDecimal("50.00"), "key-1");

    @Test
    void blockedUserIsRejected() {
        assertEquals(RejectReason.ACCOUNT_BLOCKED, new AccountStatusCheck(id -> true).check(ctx));
    }

    @Test
    void activeUserPasses() {
        assertNull(new AccountStatusCheck(id -> false).check(ctx));
    }
}