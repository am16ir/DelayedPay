package com.DelayedPay.DelayedPay.notifications.service;

import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class PushNotificationSender implements NotificationSender {

  private static final Logger log = LoggerFactory.getLogger(PushNotificationSender.class);

  @Value("${notifications.push.simulate-failure:false}")
  private boolean simulateFailure;

  @Override
  public NotificationChannel getChannel() {
    return NotificationChannel.PUSH;
  }

  @Override
  public void send(NotificationMessage message) {
    if (simulateFailure) {
      throw new IllegalStateException("Push provider down (simulated)");
    }
    log.info("PUSH to {}: {} - {}", message.recipient(), message.title(), message.body());
  }
}
