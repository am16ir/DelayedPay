package com.DelayedPay.DelayedPay.notifications.service;

import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import org.springframework.stereotype.Component;

@Component
public class PushNotificationSender implements NotificationSender {

  @Override
  public NotificationChannel getChannel() {
    return NotificationChannel.PUSH;
  }

  @Override
  public void send(NotificationMessage message) {
    // TODO: Integrate Push provider.
    throw new UnsupportedOperationException("Push provider is not implemented yet");
  }
}
