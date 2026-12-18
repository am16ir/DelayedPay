package com.DelayedPay.DelayedPay.notifications.listener;

import static org.mockito.Mockito.*;

import com.DelayedPay.DelayedPay.notifications.domain.NotificationEventType;
import com.DelayedPay.DelayedPay.notifications.service.NotificationService;
import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentFailedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentNotificationListenerTest {

  @Mock private NotificationService notificationService;

  private PaymentNotificationListener listener;

  @BeforeEach
  void setUp() {
    listener = new PaymentNotificationListener(notificationService);
  }

  @Test
  void shouldCreateNotificationsForCompletedPayment() {

    UUID transactionId = UUID.randomUUID();

    PaymentCompletedEvent event =
        new PaymentCompletedEvent(
            "PAY-123",
            transactionId.toString(),
            "AQUACO",
            "BILL-456",
            "01012345678",
            new BigDecimal("100.00"),
            new BigDecimal("2.50"),
            new BigDecimal("102.50"),
            Instant.now());

    listener.handlePaymentCompleted(event);

    verify(notificationService)
        .createNotifications(transactionId, NotificationEventType.PAYMENT_COMPLETED);
  }

  @Test
  void shouldCreateNotificationsForFailedPayment() {

    UUID transactionId = UUID.randomUUID();

    PaymentFailedEvent event =
        new PaymentFailedEvent(
            "PAY-123",
            transactionId.toString(),
            "AQUACO",
            "01012345678",
            new BigDecimal("102.50"),
            "Biller rejected payment",
            Instant.now());

    listener.handlePaymentFailed(event);

    verify(notificationService)
        .createNotifications(transactionId, NotificationEventType.PAYMENT_FAILED);
  }
}
