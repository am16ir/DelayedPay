package com.DelayedPay.DelayedPay.notifications.service;

import com.DelayedPay.DelayedPay.notifications.domain.Notification;
import com.DelayedPay.DelayedPay.notifications.domain.NotificationAttempt;
import com.DelayedPay.DelayedPay.notifications.domain.NotificationAttemptResult;
import com.DelayedPay.DelayedPay.notifications.domain.NotificationEventType;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationAttemptRepository;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationDataRepository;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationRepository;
import com.DelayedPay.DelayedPay.payment.domain.NotificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class NotificationWorker {

  private final NotificationRepository notificationRepository;
  private final NotificationAttemptRepository attemptRepository;
  private final List<NotificationSender> senders;
  private final NotificationDataRepository dataRepository;
  private final NotificationMessageBuilder messageBuilder;

  public NotificationWorker(
      NotificationRepository notificationRepository,
      NotificationAttemptRepository attemptRepository,
      List<NotificationSender> senders,
      NotificationDataRepository dataRepository,
      NotificationMessageBuilder messageBuilder) {
    this.notificationRepository = notificationRepository;
    this.attemptRepository = attemptRepository;
    this.senders = senders;
    this.dataRepository = dataRepository;
    this.messageBuilder = messageBuilder;
  }

  @Scheduled(fixedDelay = 5000)
  @Transactional
  public void processPendingNotifications() {
    List<Notification> pendingNotifications =
        notificationRepository.findByStatusAndNextAttemptAtLessThanEqual(
            NotificationStatus.PENDING, Instant.now());

    for (Notification notification : pendingNotifications) {
      process(notification);
    }
  }

  private void process(Notification notification) {

    Instant now = Instant.now();
    int attemptNumber = notification.getAttempts() + 1;

    try {
      NotificationSender sender =
          senders.stream()
              .filter(s -> s.getChannel() == notification.getChannel())
              .findFirst()
              .orElseThrow(() ->
                  new IllegalStateException("No sender found for " + notification.getChannel()));
      var payment =
          dataRepository
              .findByTransactionId(notification.getPaymentTransactionId())
              .orElseThrow(() ->
                  new IllegalStateException(
                      "Payment data not found for notification: "
                          + notification.getNotificationId()));

      var eventType = NotificationEventType.valueOf(notification.getEventType());

      NotificationMessage message = messageBuilder.build(payment, eventType);

      sender.send(message);

      notification.recordAttempt(now, null);
      notification.markDelivered(now);

      attemptRepository.save(
          new NotificationAttempt(
              UUID.randomUUID(),
              notification.getNotificationId(),
              attemptNumber,
              now,
              NotificationAttemptResult.SUCCESS,
              null));

    } catch (Exception exception) {
      String error = exception.getMessage();

      notification.recordAttempt(now, error);

      attemptRepository.save(
          new NotificationAttempt(
              UUID.randomUUID(),
              notification.getNotificationId(),
              attemptNumber,
              now,
              NotificationAttemptResult.FAILED,
              error));

      if (attemptNumber >= 4) {
        notification.markUndelivered(now);
      } else {
        long retryDelaySeconds =
            switch (attemptNumber) {
              case 1 -> 10;
              case 2 -> 30;
              case 3 -> 60;
              default -> throw new IllegalStateException("Unexpected attempt number");
            };

        notification.scheduleRetry(now.plusSeconds(retryDelaySeconds));
      }
    }

    notificationRepository.save(notification);
  }
}
