package com.DelayedPay.DelayedPay.notifications.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.DelayedPay.DelayedPay.notifications.domain.Notification;
import com.DelayedPay.DelayedPay.notifications.domain.NotificationAttempt;
import com.DelayedPay.DelayedPay.notifications.domain.NotificationAttemptResult;
import com.DelayedPay.DelayedPay.notifications.domain.NotificationEventType;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationAttemptRepository;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationDataRepository;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationRepository;
import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import com.DelayedPay.DelayedPay.payment.domain.NotificationStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationWorkerTest {

  @Mock private NotificationRepository notificationRepository;

  @Mock private NotificationAttemptRepository attemptRepository;

  @Mock private NotificationDataRepository dataRepository;

  @Mock private NotificationSender sender;

  private NotificationWorker worker;
  private Notification notification;
  private UUID transactionId;

  @BeforeEach
  void setUp() {
    transactionId = UUID.randomUUID();

    notification =
        new Notification(
            UUID.randomUUID(),
            transactionId,
            NotificationChannel.SMS,
            NotificationEventType.PAYMENT_COMPLETED.name(),
            Instant.now());

    NotificationMessageBuilder messageBuilder = new NotificationMessageBuilder();

    worker =
        new NotificationWorker(
            notificationRepository,
            attemptRepository,
            List.of(sender),
            dataRepository,
            messageBuilder);
  }

  private void preparePaymentData() {
    var payment =
        new NotificationDataRepository.NotificationPaymentData(
            "PAY-123", "AquaCo", "01012345678", new BigDecimal("100.00"), "COMPLETED", null);

    when(dataRepository.findByTransactionId(transactionId)).thenReturn(Optional.of(payment));
  }

  @Test
  void shouldRetryAfter10Then20Then60SecondsAndEventuallyBecomeUndelivered() {

    preparePaymentData();
    when(sender.getChannel()).thenReturn(NotificationChannel.SMS);

    when(notificationRepository.findByStatusAndNextAttemptAtLessThanEqual(
            eq(NotificationStatus.PENDING), any(Instant.class)))
        .thenReturn(List.of(notification));

    doThrow(new RuntimeException("Provider unavailable"))
        .when(sender)
        .send(any(NotificationMessage.class));

    long[] expectedDelays = {10, 30, 60};

    for (int i = 0; i < 3; i++) {
      Instant before = Instant.now();

      worker.processPendingNotifications();

      assertEquals(NotificationStatus.PENDING, notification.getStatus());
      assertEquals(i + 1, notification.getAttempts());

      long actualDelayMillis = Duration.between(before, notification.getNextAttemptAt()).toMillis();

      assertTrue(
          actualDelayMillis >= expectedDelays[i] * 1000 - 1000
              && actualDelayMillis <= expectedDelays[i] * 1000 + 1000);
    }

    // Fourth failed attempt: no more retries.
    worker.processPendingNotifications();

    assertEquals(NotificationStatus.UNDELIVERED, notification.getStatus());
    assertEquals(4, notification.getAttempts());
    assertNull(notification.getNextAttemptAt());

    verify(sender, times(4)).send(any(NotificationMessage.class));
    verify(attemptRepository, times(4)).save(any(NotificationAttempt.class));
  }

  @Test
  void shouldMarkNotificationAsDeliveredWhenSendingSucceeds() {

    preparePaymentData();
    when(sender.getChannel()).thenReturn(NotificationChannel.SMS);

    when(notificationRepository.findByStatusAndNextAttemptAtLessThanEqual(
            eq(NotificationStatus.PENDING), any(Instant.class)))
        .thenReturn(List.of(notification));

    worker.processPendingNotifications();

    assertEquals(NotificationStatus.DELIVERED, notification.getStatus());
    assertEquals(1, notification.getAttempts());
    assertNull(notification.getNextAttemptAt());

    verify(sender, times(1)).send(any(NotificationMessage.class));
    verify(attemptRepository)
        .save(argThat(attempt -> attempt.getResult() == NotificationAttemptResult.SUCCESS));
  }

  @Test
  void shouldRetryWhenPaymentDataIsMissing() {

    when(notificationRepository.findByStatusAndNextAttemptAtLessThanEqual(
            eq(NotificationStatus.PENDING), any(Instant.class)))
        .thenReturn(List.of(notification));

    when(dataRepository.findByTransactionId(transactionId)).thenReturn(Optional.empty());

    when(sender.getChannel()).thenReturn(NotificationChannel.SMS);

    worker.processPendingNotifications();

    assertEquals(NotificationStatus.PENDING, notification.getStatus());
    assertEquals(1, notification.getAttempts());
    assertNotNull(notification.getLastError());

    verify(sender, never()).send(any(NotificationMessage.class));
    verify(attemptRepository).save(any(NotificationAttempt.class));
  }

  @Test
  void shouldRetryWhenSenderIsMissing() {

    NotificationWorker workerWithoutSender =
        new NotificationWorker(
            notificationRepository,
            attemptRepository,
            List.of(), // No sender registered
            dataRepository,
            new NotificationMessageBuilder());

    when(notificationRepository.findByStatusAndNextAttemptAtLessThanEqual(
            eq(NotificationStatus.PENDING), any(Instant.class)))
        .thenReturn(List.of(notification));

    workerWithoutSender.processPendingNotifications();

    assertEquals(NotificationStatus.PENDING, notification.getStatus());
    assertEquals(1, notification.getAttempts());
    assertNotNull(notification.getLastError());

    verify(attemptRepository).save(any(NotificationAttempt.class));
  }
}
