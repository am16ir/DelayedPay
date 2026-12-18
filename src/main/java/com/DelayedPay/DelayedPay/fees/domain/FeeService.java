package com.DelayedPay.DelayedPay.fees.domain;

import com.DelayedPay.DelayedPay.shared.interfaces.FeeStrategy;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

@Service
public class FeeService {
  private final FeeConfigProvider configProvider;
  private final BillerFeeTypeLookup feeTypes;

  public FeeService(FeeConfigProvider configProvider, BillerFeeTypeLookup feeTypes) {
    this.configProvider = configProvider;
    this.feeTypes = feeTypes;
  }

  public BigDecimal calculateCommission(BigDecimal fee) {
    return new CommissionCalculator(configProvider.current().commissionRate())
        .calculateCommission(fee);
  }

  public BigDecimal calculateFee(String billerCode, BigDecimal amount, LocalDate date) {
    FeeConfig config = configProvider.current();

    if (billerCode.equals(config.promoBillerCode())) {
      if (config.promoStart() != null && config.promoEnd() != null) {
        if (!date.isBefore(config.promoStart()) && !date.isAfter(config.promoEnd())) {

          return new BigDecimal("0.00");
        }
      }
    }

    FeeStrategy strategy =
        switch (feeTypes.feeTypeOf(billerCode)) {
          case FIXED -> new FixedFeeStrategy(config.fixedFee());
          case PERCENTAGE ->
              new PercentageFeeStrategy(config.percentageRate(), config.minPercentageFee());
          case TIERED ->
              new TieredFeeStrategy(
                  config.tierThreshold(), config.lowTierFee(), config.highTierFee());
        };
    return strategy.calculateFee(amount);
  }
}
