package com.DelayedPay.DelayedPay.billinquiry.domain;

public class BillerUnavailableException extends RuntimeException {
  public BillerUnavailableException(String billerCode, Throwable cause) {
    super("Biller temporarily unavailable: " + billerCode, cause);
  }
}
