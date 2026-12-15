package com.DelayedPay.DelayedPay.shared;

public class AccountStateConflictException extends RuntimeException {

  public AccountStateConflictException(String message) {
    super(message);
  }
}
