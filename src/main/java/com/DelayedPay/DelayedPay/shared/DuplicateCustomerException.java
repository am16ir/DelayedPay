package com.DelayedPay.DelayedPay.shared;

public class DuplicateCustomerException extends RuntimeException {

  public DuplicateCustomerException(String message) {
    super(message);
  }
}
