package com.DelayedPay.DelayedPay.fees;

import com.DelayedPay.DelayedPay.shared.interfaces.FeeStrategy;

import java.math.BigDecimal;
import java.time.LocalDate;

public class FeeService {
    private final FeeConfig config;
    private final CommissionCalculator commissionCalculator;
    public FeeService(FeeConfig config) {
        this.config = config;
        this.commissionCalculator = new CommissionCalculator(config.commissionRate());
    }
    public BigDecimal calculateCommission(BigDecimal fee) {
        return commissionCalculator.calculateCommission(fee);
    }
    public BigDecimal calculateFee(String billerCode, BigDecimal amount, LocalDate date) {
        if (billerCode.equals(config.promoBillerCode())) {
            if (config.promoStart()!=null && config.promoEnd()!=null) {
                if (!date.isBefore(config.promoStart()) &&  !date.isAfter(config.promoEnd())){

                    return new BigDecimal("0.00");
                }
            }
        }

        FeeStrategy strategy =
                switch (billerCode) {
                    case "ELECTROCO", "AQUACO" -> new FixedFeeStrategy(config.fixedFee());
                    case "TOPUPNET" ->
                            new PercentageFeeStrategy(config.percentageRate(), config.minPercentageFee());
                    case "NETCO" ->
                            new TieredFeeStrategy(
                                    config.tierThreshold(), config.lowTierFee(), config.highTierFee());
                    default -> throw new IllegalArgumentException("Unknown biller: " + billerCode);
                };

        return strategy.calculateFee(amount);

    }

}
