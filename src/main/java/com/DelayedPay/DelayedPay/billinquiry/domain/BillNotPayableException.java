package com.DelayedPay.DelayedPay.billinquiry.domain;

public class BillNotPayableException extends RuntimeException {

  public BillNotPayableException(String billerCode, String billRef) {
    super("Bill is not payable for biller " + billerCode + " and reference " + billRef);
  }
}
