package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

final class UnknownState implements PaymentLifecycleState {
  @Override
  public PaymentState state() {
    return PaymentState.UNKNOWN;
  }

  @Override
  public PaymentState onBillerConfirmed() {
    return PaymentState.COMPLETED;
  }

  @Override
  public PaymentState onBillerRefused() {
    return PaymentState.FAILED;
  }
}
