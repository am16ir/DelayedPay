package com.DelayedPay.DelayedPay.notifications.service;

import com.DelayedPay.DelayedPay.notifications.domain.NotificationEventType;
import com.DelayedPay.DelayedPay.notifications.repository.NotificationDataRepository.NotificationPaymentData;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class NotificationMessageBuilder {

  public NotificationMessage build(
      NotificationPaymentData payment, NotificationEventType eventType) {

    String title;
    String body;

    if (eventType == NotificationEventType.PAYMENT_COMPLETED) {
      title = "Payment successful";
      body =
          String.format(
              Locale.ROOT,
              "Your payment of EGP %s to %s was successful. Reference: %s",
              payment.totalAmount().toPlainString(),
              payment.billerName(),
              payment.paymentReference());
    } else {
      title = "Payment failed";
      body =
          String.format(
              Locale.ROOT,
              "Your payment of EGP %s to %s could not be completed. Reference: %s",
              payment.totalAmount().toPlainString(),
              payment.billerName(),
              payment.paymentReference());
    }

    return new NotificationMessage(payment.customerPhone(), title, body);
  }
}
