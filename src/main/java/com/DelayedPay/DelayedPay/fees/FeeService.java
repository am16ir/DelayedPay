package com.DelayedPay.DelayedPay.fees;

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

        throw new UnsupportedOperationException("not implemented yet");
    }

}
