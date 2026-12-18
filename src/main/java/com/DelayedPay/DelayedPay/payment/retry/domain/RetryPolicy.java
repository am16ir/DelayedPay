package com.DelayedPay.DelayedPay.payment.retry.domain;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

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
    if (response == null || response.status() == null) {
      return Outcome.STILL_UNKNOWN;
    }

    String errorCode =
        response.errorCode() == null ? "" : response.errorCode().trim().toUpperCase(Locale.ROOT);
    if ("AWAITING_CALLBACK".equals(errorCode)) {
      return Outcome.STILL_UNKNOWN;
    }

    String status = response.status().trim().toUpperCase(Locale.ROOT);
    return switch (status) {
      case "COMPLETED" -> Outcome.CONFIRMED;
      case "FAILED", "REJECTED" -> Outcome.REFUSED;
      default -> Outcome.STILL_UNKNOWN;
    };
  }

  public static Instant scheduledTimeFor(Instant unknownAt, int attemptNumber) {
    if (unknownAt == null) {
      throw new IllegalArgumentException("unknownAt must not be null");
    }
    if (attemptNumber < 1 || attemptNumber > MAX_ATTEMPTS) {
      throw new IllegalArgumentException(
          "attemptNumber must be between 1 and " + MAX_ATTEMPTS + ": " + attemptNumber);
    }
    return unknownAt.plus(DELAYS.get(attemptNumber - 1));
  }

  public static RetryDecision decideNext(
      int completedAttempts, Instant unknownAt, Instant now, PaymentState currentState) {
    if (currentState != PaymentState.UNKNOWN) {
      return new RetryDecision(DecisionType.SKIP, null);
    }
    if (completedAttempts < 0) {
      throw new IllegalArgumentException("completedAttempts must not be negative");
    }
    if (completedAttempts >= MAX_ATTEMPTS) {
      return new RetryDecision(DecisionType.EXHAUSTED, null);
    }
    int nextAttemptNumber = completedAttempts + 1;
    Instant scheduledAt = scheduledTimeFor(unknownAt, nextAttemptNumber);
    return new RetryDecision(
        DecisionType.SCHEDULE_NEXT, new RetryAttempt(nextAttemptNumber, scheduledAt));
  }

  public static String truncate(String value, int maxLength) {
    if (maxLength < 0) {
      throw new IllegalArgumentException("maxLength must not be negative");
    }
    if (value == null || value.length() <= maxLength) {
      return value;
    }
    return value.substring(0, maxLength);
  }
}
