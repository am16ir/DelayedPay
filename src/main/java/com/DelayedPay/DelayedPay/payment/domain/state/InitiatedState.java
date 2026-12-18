package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

final class InitiatedState implements PaymentLifecycleState {
  @Override
  public PaymentState state() {
    return PaymentState.INITIATED;
  }

  @Override
  public PaymentState onFundsHeld() {
    return PaymentState.FUNDS_HELD;
  }

  @Override
  public PaymentState onRejected() {
    return PaymentState.REJECTED;
  }
}
