package com.DelayedPay.DelayedPay.notifications.domain;

import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import com.DelayedPay.DelayedPay.payment.domain.NotificationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class Notification {

  @Id
  @Column(name = "notification_id", nullable = false, updatable = false)
  private UUID notificationId;

  @Column(name = "bill_payment_transaction_id", nullable = false, updatable = false)
  private UUID paymentTransactionId;

  @Enumerated(EnumType.STRING)
  @Column(name = "channel", length = 20, nullable = false, updatable = false)
  private NotificationChannel channel;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private NotificationStatus status;

  @Column(name = "attempts", nullable = false)
  private int attempts;

  @Column(name = "last_attempt_at")
  private Instant lastAttemptAt;

  @Column(name = "event_type", length = 30)
  private String eventType;

  @Column(name = "next_attempt_at")
  private Instant nextAttemptAt;

  @Column(name = "last_error", length = 1000)
  private String lastError;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected Notification() {}

  public Notification(
      UUID notificationId,
      UUID paymentTransactionId,
      NotificationChannel channel,
      String eventType,
      Instant now) {

    this.notificationId = Objects.requireNonNull(notificationId, "notificationId must not be null");
    this.paymentTransactionId =
        Objects.requireNonNull(paymentTransactionId, "paymentTransactionId must not be null");
    this.channel = Objects.requireNonNull(channel, "channel must not be null");
    this.eventType = Objects.requireNonNull(eventType, "eventType must not be null");

    this.status = NotificationStatus.PENDING;
    this.attempts = 0;
    this.nextAttemptAt = Objects.requireNonNull(now, "now must not be null");
    this.createdAt = now;
    this.updatedAt = now;
  }

  public UUID getNotificationId() {
    return notificationId;
  }

  public UUID getPaymentTransactionId() {
    return paymentTransactionId;
  }

  public NotificationChannel getChannel() {
    return channel;
  }

  public NotificationStatus getStatus() {
    return status;
  }

  public int getAttempts() {
    return attempts;
  }

  public Instant getLastAttemptAt() {
    return lastAttemptAt;
  }

  public String getEventType() {
    return eventType;
  }

  public Instant getNextAttemptAt() {
    return nextAttemptAt;
  }

  public String getLastError() {
    return lastError;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void recordAttempt(Instant attemptedAt, String error) {
    this.attempts++;
    this.lastAttemptAt = attemptedAt;
    this.lastError = error;
    this.updatedAt = attemptedAt;
  }

  public void markDelivered(Instant attemptedAt) {
    this.status = NotificationStatus.DELIVERED;
    this.nextAttemptAt = null;
    this.lastError = null;
    this.updatedAt = attemptedAt;
  }

  public void markUndelivered(Instant attemptedAt) {
    this.status = NotificationStatus.UNDELIVERED;
    this.nextAttemptAt = null;
    this.updatedAt = attemptedAt;
  }

  public void scheduleRetry(Instant nextAttemptAt) {
    this.nextAttemptAt = Objects.requireNonNull(nextAttemptAt);
    this.updatedAt = Instant.now();
  }
}
