
package com.DelayedPay.DelayedPay.notifications.listener;

import com.DelayedPay.DelayedPay.notifications.domain.NotificationEventType;
import com.DelayedPay.DelayedPay.notifications.service.NotificationService;
import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentFailedEvent;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class PaymentNotificationListener {

    private final NotificationService notificationService;

    public PaymentNotificationListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {

        UUID transactionId = UUID.fromString(event.transactionId());

        notificationService.createNotifications(
                transactionId,
                NotificationEventType.PAYMENT_COMPLETED);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentFailed(PaymentFailedEvent event) {

        UUID transactionId = UUID.fromString(event.transactionId());

        notificationService.createNotifications(
                transactionId,
                NotificationEventType.PAYMENT_FAILED);
    }
}
