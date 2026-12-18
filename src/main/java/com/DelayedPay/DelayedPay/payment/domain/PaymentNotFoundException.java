package com.DelayedPay.DelayedPay.payment.domain;

public class PaymentNotFoundException extends RuntimeException {

  private final String searchedReference;

  public PaymentNotFoundException(String searchedReference) {
    super("Payment not found for reference: " + searchedReference);
    this.searchedReference = searchedReference;
  }

  public String getSearchedReference() {
    return searchedReference;
  }
}
