package com.DelayedPay.DelayedPay.payment.retry.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy.DecisionType;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy.Outcome;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy.RetryDecision;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    @Test
    void classify_mapsConfirmedRefusedAndAwaitingCallback() {
        assertEquals(
                Outcome.CONFIRMED,
                RetryPolicy.classify(new BillerPaymentResponse("COMPLETED", "BR-1", null, null)));
        assertEquals(
                Outcome.REFUSED,
                RetryPolicy.classify(new BillerPaymentResponse("FAILED", null, "ERR_DECLINED", "declined")));
        assertEquals(
                Outcome.STILL_UNKNOWN,
                RetryPolicy.classify(
                        new BillerPaymentResponse("SENT_TO_BILLER", null, "AWAITING_CALLBACK", "pending")));
        assertEquals(
                Outcome.STILL_UNKNOWN,
                RetryPolicy.classify(new BillerPaymentResponse("UNKNOWN", null, "BILLER_TIMEOUT", "slow")));
        assertEquals(Outcome.STILL_UNKNOWN, RetryPolicy.classify(null));
    }

    @Test
    void scheduledTimeFor_returns1m5m15mOffsets() {
        Instant unknownAt = Instant.parse("2026-12-17T20:00:00Z");

        assertEquals(
                unknownAt.plus(Duration.ofMinutes(1)), RetryPolicy.scheduledTimeFor(unknownAt, 1));
        assertEquals(
                unknownAt.plus(Duration.ofMinutes(5)), RetryPolicy.scheduledTimeFor(unknownAt, 2));
        assertEquals(
                unknownAt.plus(Duration.ofMinutes(15)), RetryPolicy.scheduledTimeFor(unknownAt, 3));
    }

    @Test
    void scheduledTimeFor_rejectsInvalidAttemptOrNullTime() {
        Instant unknownAt = Instant.parse("2026-12-17T20:00:00Z");

        assertThrows(IllegalArgumentException.class, () -> RetryPolicy.scheduledTimeFor(unknownAt, 0));
        assertThrows(IllegalArgumentException.class, () -> RetryPolicy.scheduledTimeFor(unknownAt, 4));
        assertThrows(IllegalArgumentException.class, () -> RetryPolicy.scheduledTimeFor(null, 1));
    }

    @Test
    void decideNext_chainsAttemptsExhaustsAfterThreeAndSkipsNonUnknown() {
        Instant unknownAt = Instant.parse("2026-12-17T20:00:00Z");

        RetryDecision first = RetryPolicy.decideNext(0, unknownAt, unknownAt, PaymentState.UNKNOWN);
        assertEquals(DecisionType.SCHEDULE_NEXT, first.type());
        assertEquals(1, first.nextAttempt().attemptNumber());
        assertEquals(unknownAt.plus(Duration.ofMinutes(1)), first.nextAttempt().scheduledAt());

        RetryDecision second =
                RetryPolicy.decideNext(1, unknownAt, unknownAt.plusSeconds(60), PaymentState.UNKNOWN);
        assertEquals(DecisionType.SCHEDULE_NEXT, second.type());
        assertEquals(2, second.nextAttempt().attemptNumber());
        assertEquals(unknownAt.plus(Duration.ofMinutes(5)), second.nextAttempt().scheduledAt());

        RetryDecision third =
                RetryPolicy.decideNext(2, unknownAt, unknownAt.plusSeconds(300), PaymentState.UNKNOWN);
        assertEquals(DecisionType.SCHEDULE_NEXT, third.type());
        assertEquals(3, third.nextAttempt().attemptNumber());
        assertEquals(unknownAt.plus(Duration.ofMinutes(15)), third.nextAttempt().scheduledAt());

        RetryDecision exhausted =
                RetryPolicy.decideNext(3, unknownAt, unknownAt.plusSeconds(900), PaymentState.UNKNOWN);
        assertEquals(DecisionType.EXHAUSTED, exhausted.type());
        assertNull(exhausted.nextAttempt());

        RetryDecision skipped = RetryPolicy.decideNext(1, unknownAt, unknownAt, PaymentState.COMPLETED);
        assertEquals(DecisionType.SKIP, skipped.type());
        assertNull(skipped.nextAttempt());
    }

    @Test
    void truncate_limitsLengthAndPreservesNull() {
        assertNull(RetryPolicy.truncate(null, 10));
        assertEquals("abc", RetryPolicy.truncate("abc", 10));
        assertEquals("abcde", RetryPolicy.truncate("abcdefgh", 5));
        assertEquals(
                RetryPolicy.MAX_REASON_LENGTH,
                RetryPolicy.truncate("x".repeat(700), RetryPolicy.MAX_REASON_LENGTH).length());
    }
}