package com.DelayedPay.DelayedPay.fraud.domain;

// FraudCheckChainTest.java
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;


import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import com.DelayedPay.DelayedPay.shared.interfaces.PaymentCheck;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;


class FraudCheckChainTest {
    private final PaymentCheckContext ctx =
            new PaymentCheckContext("u1", "a1", new BigDecimal("50.00"), "key-1");

    @Test
    void allChecksPassGivesEmpty() {
        FraudCheckChain chain = new FraudCheckChain(List.of(c -> null, c -> null));
        assertEquals(Optional.empty(), chain.runChecks(ctx));
    }

    @Test
    void firstFailureWinsAndLaterChecksDoNotRun() {
        AtomicInteger laterCalls = new AtomicInteger();
        FraudCheckChain chain =
                new FraudCheckChain(
                        List.of(
                                c -> null,
                                c -> RejectReason.ACCOUNT_BLOCKED,
                                c -> {
                                    laterCalls.incrementAndGet();
                                    return RejectReason.DAILY_LIMIT_EXCEEDED;
                                }));

        assertEquals(Optional.of(RejectReason.ACCOUNT_BLOCKED), chain.runChecks(ctx));
        assertEquals(0, laterCalls.get());
    }

    @Test
    void orderDecidesWhichReasonIsReported() {
        PaymentCheck blocked = c -> RejectReason.ACCOUNT_BLOCKED;
        PaymentCheck daily = c -> RejectReason.DAILY_LIMIT_EXCEEDED;

        assertEquals(
                Optional.of(RejectReason.ACCOUNT_BLOCKED),
                new FraudCheckChain(List.of(blocked, daily)).runChecks(ctx));
        assertEquals(
                Optional.of(RejectReason.DAILY_LIMIT_EXCEEDED),
                new FraudCheckChain(List.of(daily, blocked)).runChecks(ctx));
    }
}