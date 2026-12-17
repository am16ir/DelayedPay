package com.DelayedPay.DelayedPay.payment.domain;

public enum PaymentState {
  INITIATED,
  FUNDS_HELD,
  SENT_TO_BILLER,
  COMPLETED,
  FAILED,
  UNKNOWN,
  REJECTED,
  REFUNDED
}
