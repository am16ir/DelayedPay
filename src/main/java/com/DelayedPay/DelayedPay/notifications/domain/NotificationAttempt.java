package com.DelayedPay.DelayedPay.notifications.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
    name = "notification_attempts",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uq_notification_attempt_number",
          columnNames = {"notification_id", "attempt_number"})
    })
public class NotificationAttempt {

  @Id
  @Column(name = "attempt_id", nullable = false, updatable = false)
  private UUID attemptId;

  @Column(name = "notification_id", nullable = false, updatable = false)
  private UUID notificationId;

  @Column(name = "attempt_number", nullable = false, updatable = false)
  private int attemptNumber;

  @Column(name = "attempted_at", nullable = false, updatable = false)
  private Instant attemptedAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "result", length = 20, nullable = false, updatable = false)
  private NotificationAttemptResult result;

  @Column(name = "error_message", length = 1000)
  private String errorMessage;

  protected NotificationAttempt() {}

  public NotificationAttempt(
      UUID attemptId,
      UUID notificationId,
      int attemptNumber,
      Instant attemptedAt,
      NotificationAttemptResult result,
      String errorMessage) {

    this.attemptId = Objects.requireNonNull(attemptId);
    this.notificationId = Objects.requireNonNull(notificationId);
    this.attemptedAt = Objects.requireNonNull(attemptedAt);
    this.result = Objects.requireNonNull(result);

    if (attemptNumber < 1 || attemptNumber > 4) {
      throw new IllegalArgumentException("Attempt number must be between 1 and 4");
    }

    this.attemptNumber = attemptNumber;
    this.errorMessage = errorMessage;
  }

  public UUID getAttemptId() {
    return attemptId;
  }

  public UUID getNotificationId() {
    return notificationId;
  }

  public int getAttemptNumber() {
    return attemptNumber;
  }

  public Instant getAttemptedAt() {
    return attemptedAt;
  }

  public NotificationAttemptResult getResult() {
    return result;
  }

  public String getErrorMessage() {
    return errorMessage;
  }
}
