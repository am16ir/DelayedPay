package com.DelayedPay.DelayedPay.shared;

public class UnauthorizedOperationException extends RuntimeException {

  public UnauthorizedOperationException(String message) {
    super(message);
  }
}
