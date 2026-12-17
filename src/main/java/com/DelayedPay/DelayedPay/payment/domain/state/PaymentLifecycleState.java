package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.InvalidPaymentStateTransitionException;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;

public interface PaymentLifecycleState {
  PaymentState state();

  default PaymentState onFundsHeld() {
    throw new InvalidPaymentStateTransitionException(state(), "FUNDS_HELD");
  }

  default PaymentState onRejected() {
    throw new InvalidPaymentStateTransitionException(state(), "REJECTED");
  }

  default PaymentState onSentToBiller() {
    throw new InvalidPaymentStateTransitionException(state(), "SENT_TO_BILLER");
  }

  default PaymentState onBillerConfirmed() {
    throw new InvalidPaymentStateTransitionException(state(), "BILLER_CONFIRMED");
  }

  default PaymentState onBillerRefused() {
    throw new InvalidPaymentStateTransitionException(state(), "BILLER_REFUSED");
  }

  default PaymentState onTimeout() {
    throw new InvalidPaymentStateTransitionException(state(), "TIMEOUT");
  }

  default PaymentState onHoldReleased() {
    throw new InvalidPaymentStateTransitionException(state(), "HOLD_RELEASED");
  }
}
