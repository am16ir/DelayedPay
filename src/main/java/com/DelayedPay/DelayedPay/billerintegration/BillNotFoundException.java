package com.DelayedPay.DelayedPay.billerintegration;

public class BillNotFoundException extends RuntimeException {

  private final String billerCode;
  private final String billRef;

  public BillNotFoundException(String billerCode, String billRef, String message) {
    super(message);
    this.billerCode = billerCode;
    this.billRef = billRef;
  }

  public String getBillerCode() {
    return billerCode;
  }

  public String getBillRef() {
    return billRef;
  }
}
