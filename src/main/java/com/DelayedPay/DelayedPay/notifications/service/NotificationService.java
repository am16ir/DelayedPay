package com.DelayedPay.DelayedPay.notifications.service;

import com.DelayedPay.DelayedPay.notifications.domain.Notification;
import com.DelayedPay.DelayedPay.notifications.domain.NotificationEventType;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationRepository;
import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;


@Service
public class NotificationService {

  private final NotificationRepository notificationRepository;

  public NotificationService(NotificationRepository notificationRepository) {
    this.notificationRepository = notificationRepository;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void createNotifications(UUID paymentTransactionId, NotificationEventType eventType) {

    Instant now = Instant.now();

    List<Notification> notifications =
        Arrays.stream(NotificationChannel.values())
            .map(channel ->
                new Notification(
                    UUID.randomUUID(), paymentTransactionId, channel, eventType.name(), now))
            .toList();

    notificationRepository.saveAll(notifications);
  }
}
