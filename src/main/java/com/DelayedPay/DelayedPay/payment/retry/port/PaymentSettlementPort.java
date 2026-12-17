package com.DelayedPay.DelayedPay.payment.retry.port;

import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import java.math.BigDecimal;

public interface PaymentSettlementPort {

    @FunctionalInterface
    interface CommissionPort {
        BigDecimal resolveCommission(BigDecimal feeAmount);
    }

    void settleCompleted(PaymentRecord payment);

    void settleRefused(PaymentRecord payment, String reasonCode, String details);
}