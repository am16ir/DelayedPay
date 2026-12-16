package com.DelayedPay.DelayedPay.fraud.domain;

import java.math.BigDecimal;

public interface DailyUsageLookup {
    BigDecimal dailyLimit(String accountId);

    BigDecimal usedToday(String accountId);
}