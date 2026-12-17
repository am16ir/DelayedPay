package com.DelayedPay.DelayedPay.notifications.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.DelayedPay.DelayedPay.notifications.domain.Notification;
import com.DelayedPay.DelayedPay.notifications.domain.NotificationEventType;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationRepository;
import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

  @Mock private NotificationRepository notificationRepository;

  private NotificationService notificationService;

  @BeforeEach
  void setUp() {
    notificationService = new NotificationService(notificationRepository);
  }

  @Test
  void shouldCreateSmsAndPushNotificationsWhenPaymentCompletes() {

    UUID transactionId = UUID.randomUUID();

    notificationService.createNotifications(transactionId, NotificationEventType.PAYMENT_COMPLETED);

    ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);

    verify(notificationRepository).saveAll(captor.capture());

    List<Notification> notifications = captor.getValue();

    assertEquals(2, notifications.size());

    assertTrue(notifications.stream().anyMatch(n -> n.getChannel() == NotificationChannel.SMS));

    assertTrue(notifications.stream().anyMatch(n -> n.getChannel() == NotificationChannel.PUSH));

    assertTrue(
        notifications.stream().allMatch(n -> n.getPaymentTransactionId().equals(transactionId)));

    assertTrue(notifications.stream().allMatch(n -> n.getEventType().equals("PAYMENT_COMPLETED")));
  }

  @Test
  void shouldCreateNotificationsWhenPaymentFails() {

    UUID transactionId = UUID.randomUUID();

    notificationService.createNotifications(transactionId, NotificationEventType.PAYMENT_FAILED);

    ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);

    verify(notificationRepository).saveAll(captor.capture());

    List<Notification> notifications = captor.getValue();

    assertEquals(2, notifications.size());

    assertTrue(notifications.stream().allMatch(n -> n.getEventType().equals("PAYMENT_FAILED")));
  }
}
