package com.DelayedPay.DelayedPay.payment.retry.domain;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public final class RetryPolicy {

    public static final int MAX_ATTEMPTS = 3;
    public static final List<Duration> DELAYS =
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));
    public static final int MAX_REASON_LENGTH = 500;
    public static final int MAX_BILLER_REF_LENGTH = 128;

    private RetryPolicy() {}

    public enum Outcome {
        CONFIRMED,
        REFUSED,
        STILL_UNKNOWN
    }

    public enum DecisionType {
        SCHEDULE_NEXT,
        EXHAUSTED,
        SKIP
    }

    public record RetryAttempt(int attemptNumber, Instant scheduledAt) {}

    public record RetryDecision(DecisionType type, RetryAttempt nextAttempt) {}

    public static Outcome classify(BillerPaymentResponse response) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    public static Instant scheduledTimeFor(Instant unknownAt, int attemptNumber) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    public static RetryDecision decideNext(
            int completedAttempts, Instant unknownAt, Instant now, PaymentState currentState) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    public static String truncate(String value, int maxLength) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }
}