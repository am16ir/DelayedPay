package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

final class FundsHeldState implements PaymentLifecycleState {
  @Override
  public PaymentState state() {
    return PaymentState.FUNDS_HELD;
  }

  @Override
  public PaymentState onSentToBiller() {
    return PaymentState.SENT_TO_BILLER;
  }
}
