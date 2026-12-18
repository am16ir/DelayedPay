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
    return calculateFeeBreakdown(billerCode, amount, date).fee();
  }

  public FeeCalculation calculateFeeBreakdown(
      String billerCode, BigDecimal amount, LocalDate date) {
    FeeConfig config = configProvider.current();
    if (isPromoActive(billerCode, config, date)) {
      return new FeeCalculation(new BigDecimal("0.00"), true);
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
    return new FeeCalculation(strategy.calculateFee(amount), false);
  }

  public boolean isPromoActive(String billerCode, LocalDate date) {
    return isPromoActive(billerCode, configProvider.current(), date);
  }

  private static boolean isPromoActive(String billerCode, FeeConfig config, LocalDate date) {
    if (billerCode == null || !billerCode.equals(config.promoBillerCode())) {
      return false;
    }
    if (config.promoStart() == null || config.promoEnd() == null) {
      return false;
    }
    return !date.isBefore(config.promoStart()) && !date.isAfter(config.promoEnd());
  }
}
