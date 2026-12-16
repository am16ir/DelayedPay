package com.DelayedPay.DelayedPay.fraud.domain;


import com.DelayedPay.DelayedPay.shared.interfaces.PaymentCheck;
import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;

import java.math.BigDecimal;

public class DailyLimitCheck implements PaymentCheck {

    private final DailyUsageLookup usage;

    public DailyLimitCheck(DailyUsageLookup usage) {
        this.usage = usage;
    }

    @Override
    public RejectReason check(PaymentCheckContext context) {
        BigDecimal projected = usage.usedToday(context.accountId()).add(context.amount());
        return projected.compareTo(usage.dailyLimit(context.accountId())) > 0
                ? RejectReason.DAILY_LIMIT_EXCEEDED
                : null; // landing exactly on the limit is accepted
    }
}