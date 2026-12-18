package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

final class CompletedState implements PaymentLifecycleState {
  @Override
  public PaymentState state() {
    return PaymentState.COMPLETED;
  }
}
