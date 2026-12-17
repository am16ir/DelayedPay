package com.DelayedPay.DelayedPay.notifications.domain;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.DelayedPay.DelayedPay.notifications.repository.NotificationRepository;
import com.DelayedPay.DelayedPay.notifications.service.NotificationService;
import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import com.DelayedPay.DelayedPay.payment.domain.NotificationStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

  @Mock private NotificationRepository notificationRepository;

  @InjectMocks private NotificationService notificationService;

  @Test
  void shouldCreateSmsAndPushNotificationsForPayment() {
    // Arrange
    UUID paymentTransactionId = UUID.randomUUID();

    // Act
    notificationService.createNotifications(
        paymentTransactionId, NotificationEventType.PAYMENT_COMPLETED);

    // Assert
    ArgumentCaptor<Iterable<Notification>> captor = ArgumentCaptor.forClass(Iterable.class);

    verify(notificationRepository).saveAll(captor.capture());

    List<Notification> notifications = new ArrayList<>();
    captor.getValue().forEach(notifications::add);

    assertEquals(2, notifications.size());

    assertTrue(notifications.stream().anyMatch(n -> n.getChannel() == NotificationChannel.SMS));

    assertTrue(notifications.stream().anyMatch(n -> n.getChannel() == NotificationChannel.PUSH));

    for (Notification notification : notifications) {
      assertEquals(paymentTransactionId, notification.getPaymentTransactionId());
      assertEquals(NotificationStatus.PENDING, notification.getStatus());
      assertEquals("PAYMENT_COMPLETED", notification.getEventType());
      assertEquals(0, notification.getAttempts());
      assertNotNull(notification.getNextAttemptAt());
    }

    verifyNoMoreInteractions(notificationRepository);
  }
}
