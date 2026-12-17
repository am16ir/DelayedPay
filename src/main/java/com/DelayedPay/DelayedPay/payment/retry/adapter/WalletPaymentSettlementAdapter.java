package com.DelayedPay.DelayedPay.payment.retry.adapter;

import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;

public class WalletPaymentSettlementAdapter implements PaymentSettlementPort {

    public static final String ACTOR_ID = "retry-scheduler";
    public static final String ACTOR_COMPONENT = "payment-retry";

    private final WalletOperations walletOperations;
    private final CommissionPort commissionPort;

    public WalletPaymentSettlementAdapter(
            WalletOperations walletOperations, CommissionPort commissionPort) {
        this.walletOperations = walletOperations;
        this.commissionPort = commissionPort;
    }

    @Override
    public void settleCompleted(PaymentRecord payment) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public void settleRefused(PaymentRecord payment, String reasonCode, String details) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }
}