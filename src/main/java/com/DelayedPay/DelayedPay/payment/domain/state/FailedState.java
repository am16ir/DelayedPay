package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

final class FailedState implements PaymentLifecycleState {
  @Override
  public PaymentState state() {
    return PaymentState.FAILED;
  }

  @Override
  public PaymentState onHoldReleased() {
    return PaymentState.REFUNDED;
  }
}
