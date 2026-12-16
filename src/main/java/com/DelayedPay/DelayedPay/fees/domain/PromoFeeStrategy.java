package com.DelayedPay.DelayedPay.fees.domain;

import com.DelayedPay.DelayedPay.shared.interfaces.FeeStrategy;
import java.math.BigDecimal;

public class PromoFeeStrategy implements FeeStrategy {

  @Override
  public BigDecimal calculateFee(BigDecimal amount) {
    return new BigDecimal("0.00");
  }
}
