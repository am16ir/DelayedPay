package com.DelayedPay.DelayedPay.payment.domain.state;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import java.util.Map;
import java.util.Objects;

public final class PaymentStateMachine {
  private static final Map<PaymentState, PaymentLifecycleState> STATES =
      Map.of(
          PaymentState.INITIATED, new InitiatedState(),
          PaymentState.FUNDS_HELD, new FundsHeldState(),
          PaymentState.SENT_TO_BILLER, new SentToBillerState(),
          PaymentState.COMPLETED, new CompletedState(),
          PaymentState.FAILED, new FailedState(),
          PaymentState.UNKNOWN, new UnknownState(),
          PaymentState.REJECTED, new RejectedState(),
          PaymentState.REFUNDED, new RefundedState());

  private PaymentStateMachine() {}

  public static PaymentLifecycleState of(PaymentState state) {
    Objects.requireNonNull(state, "Payment state must not be null");
    return STATES.get(state);
  }
}
