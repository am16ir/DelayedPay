package com.DelayedPay.DelayedPay.payment.retry.port;

import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import java.math.BigDecimal;

public interface PaymentSettlementPort {

  String RETRY_ACTOR_ID = "RETRY_SCHEDULER";
  String RETRY_ACTOR_COMPONENT = "RETRY_SCHEDULER";

  @FunctionalInterface
  interface CommissionPort {
    BigDecimal resolveCommission(BigDecimal feeAmount);
  }

  default void settleCompleted(PaymentRecord payment) {
    settleCompleted(payment, RETRY_ACTOR_ID, RETRY_ACTOR_COMPONENT);
  }

  void settleCompleted(PaymentRecord payment, String actorId, String actorComponent);

  default void settleRefused(PaymentRecord payment, String reasonCode, String details) {
    settleRefused(payment, reasonCode, details, RETRY_ACTOR_ID, RETRY_ACTOR_COMPONENT);
  }

  void settleRefused(
      PaymentRecord payment,
      String reasonCode,
      String details,
      String actorId,
      String actorComponent);
}
