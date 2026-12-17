package com.DelayedPay.DelayedPay.payment.domain;

public class InvalidPaymentReferenceException extends RuntimeException {

  public InvalidPaymentReferenceException(String message) {
    super(message);
  }
}
