
package com.DelayedPay.DelayedPay.fees;

import com.DelayedPay.DelayedPay.shared.interfaces.FeeStrategy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public class FixedFeeStrategy implements FeeStrategy {

    private final BigDecimal fixedFee;

    public FixedFeeStrategy(BigDecimal fixedFee) {
        this.fixedFee = Objects.requireNonNull(
                fixedFee, "Fixed fee cannot be null"
        );

        if (fixedFee.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(
                    "Fixed fee cannot be negative"
            );
        }
    }

    @Override
    public BigDecimal calculateFee(BigDecimal amount) {
        Objects.requireNonNull(amount, "Payment amount cannot be null");

        return fixedFee.setScale(2, RoundingMode.HALF_UP);
    }
}
