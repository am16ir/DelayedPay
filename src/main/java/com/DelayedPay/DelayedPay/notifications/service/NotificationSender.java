package com.DelayedPay.DelayedPay.notifications.service;

import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;

public interface NotificationSender {
  NotificationChannel getChannel();

  void send(NotificationMessage message);
}
