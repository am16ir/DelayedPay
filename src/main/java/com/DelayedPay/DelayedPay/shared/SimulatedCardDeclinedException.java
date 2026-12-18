package com.DelayedPay.DelayedPay.shared;

public class SimulatedCardDeclinedException extends RuntimeException {

  public SimulatedCardDeclinedException(String message) {
    super(message);
  }
}
