package com.DelayedPay.DelayedPay.fees.domain;

public interface BillerFeeTypeLookup {
  FeeType feeTypeOf(String billerCode);
}
