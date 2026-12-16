package com.DelayedPay.DelayedPay.fees.domain;

import com.DelayedPay.DelayedPay.shared.interfaces.FeeStrategy;
import java.math.BigDecimal;
import java.math.RoundingMode;

public class PercentageFeeStrategy implements FeeStrategy {
  private final BigDecimal minimumFee;
  private final BigDecimal percentageRateFee;

  public PercentageFeeStrategy(BigDecimal percentageRateFee, BigDecimal minimumFee) {
    this.percentageRateFee = percentageRateFee;
    this.minimumFee = minimumFee;
  }

  @Override
  public BigDecimal calculateFee(BigDecimal amount) {
    BigDecimal fee = amount.multiply(percentageRateFee);
    fee = fee.max(minimumFee);
    return fee.setScale(2, RoundingMode.HALF_UP);
  }
}
