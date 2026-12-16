package com.DelayedPay.DelayedPay.fraud.domain;


import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import com.DelayedPay.DelayedPay.shared.interfaces.PaymentCheck;

public class SingleLimitCheck implements PaymentCheck {

    private final LimitConfigProvider limits;

    public SingleLimitCheck(LimitConfigProvider limits) {
        this.limits = limits;
    }

    @Override
    public RejectReason check(PaymentCheckContext context) {
        LimitConfig config = limits.current();
        // compareTo, never equals: 5.0 and 5.00 are equal in value but not in BigDecimal.equals
        if (context.amount().compareTo(config.minSinglePayment()) < 0) {
            return RejectReason.BELOW_MIN_AMOUNT;
        }
        if (context.amount().compareTo(config.maxSinglePayment()) > 0) {
            return RejectReason.SINGLE_LIMIT_EXCEEDED;
        }
        return null; // limits are inclusive (US-18)
    }
}