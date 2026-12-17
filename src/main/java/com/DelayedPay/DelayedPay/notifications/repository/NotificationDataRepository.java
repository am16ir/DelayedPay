package com.DelayedPay.DelayedPay.notifications.repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface NotificationDataRepository {

  Optional<NotificationPaymentData> findByTransactionId(UUID transactionId);

  record NotificationPaymentData(
      String paymentReference,
      String billerName,
      String customerPhone,
      BigDecimal totalAmount,
      String paymentState,
      String failureReason) {}
}
