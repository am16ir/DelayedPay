package com.DelayedPay.DelayedPay.fees.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PromoFeeStrategyTest {

  private final PromoFeeStrategy strategy = new PromoFeeStrategy();

  @Test
  void chargesNoFeeAtMinimumPayment() {
    assertEquals(new BigDecimal("0.00"), strategy.calculateFee(new BigDecimal("5.00")));
  }

  @Test
  void chargesNoFeeAtMaximumPayment() {
    assertEquals(new BigDecimal("0.00"), strategy.calculateFee(new BigDecimal("10000.00")));
  }
}
