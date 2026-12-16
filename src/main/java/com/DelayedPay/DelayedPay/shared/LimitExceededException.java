package com.DelayedPay.DelayedPay.shared;

public class LimitExceededException extends RuntimeException {

  public LimitExceededException(String message) {
    super(message);
  }
}
