package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

final class RefundedState implements PaymentLifecycleState {
  @Override
  public PaymentState state() {
    return PaymentState.REFUNDED;
  }
}
