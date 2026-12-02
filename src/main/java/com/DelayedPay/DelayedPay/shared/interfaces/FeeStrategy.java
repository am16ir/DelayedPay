package com.DelayedPay.DelayedPay.shared.interfaces;

import java.math.BigDecimal;

public interface FeeStrategy {
    BigDecimal calculateFee(BigDecimal amount);
}