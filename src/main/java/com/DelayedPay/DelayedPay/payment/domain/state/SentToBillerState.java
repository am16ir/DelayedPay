package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

final class SentToBillerState implements PaymentLifecycleState {
  @Override
  public PaymentState state() {
    return PaymentState.SENT_TO_BILLER;
  }

  @Override
  public PaymentState onBillerConfirmed() {
    return PaymentState.COMPLETED;
  }

  @Override
  public PaymentState onBillerRefused() {
    return PaymentState.FAILED;
  }

  @Override
  public PaymentState onTimeout() {
    return PaymentState.UNKNOWN;
  }
}
