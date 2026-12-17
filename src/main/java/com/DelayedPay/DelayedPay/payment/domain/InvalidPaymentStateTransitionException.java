package com.DelayedPay.DelayedPay.payment.domain;

public class InvalidPaymentStateTransitionException extends RuntimeException {
  private final PaymentState currentState;
  private final String event;

  public InvalidPaymentStateTransitionException(PaymentState currentState, String event) {
    super("Cannot apply event '" + event + "' while payment is in state " + currentState);
    this.currentState = currentState;
    this.event = event;
  }

  public PaymentState getCurrentState() {
    return currentState;
  }

  public String getEvent() {
    return event;
  }
}
