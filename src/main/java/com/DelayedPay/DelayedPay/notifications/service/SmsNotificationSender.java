package com.DelayedPay.DelayedPay.notifications.service;

import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import org.springframework.stereotype.Component;

@Component
public class SmsNotificationSender implements NotificationSender {

  @Override
  public NotificationChannel getChannel() {
    return NotificationChannel.SMS;
  }

  @Override
  public void send(NotificationMessage message) {
    // TODO: Integrate SMS provider.
    throw new UnsupportedOperationException("SMS provider is not implemented yet");
  }
}
