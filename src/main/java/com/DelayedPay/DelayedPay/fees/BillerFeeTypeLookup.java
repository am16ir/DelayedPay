package com.DelayedPay.DelayedPay.fees;

public interface BillerFeeTypeLookup {
  FeeType feeTypeOf(String billerCode);
}
