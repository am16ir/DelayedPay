package com.DelayedPay.DelayedPay.notifications.service;

import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SmsNotificationSender implements NotificationSender {
  private static final Logger log = LoggerFactory.getLogger(SmsNotificationSender.class);

  @Value("${notifications.sms.simulate-failure:false}")
  private boolean simulateFailure;

  @Override
  public NotificationChannel getChannel() {
    return NotificationChannel.SMS;
  }

  @Override
  public void send(NotificationMessage m) {
    if (simulateFailure) throw new IllegalStateException("SMS provider down (simulated)");
    log.info("SMS to {}: {} - {}", m.recipient(), m.title(), m.body());
  }
}
