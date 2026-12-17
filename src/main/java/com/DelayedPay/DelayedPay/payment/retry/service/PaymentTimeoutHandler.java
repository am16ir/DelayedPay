package com.DelayedPay.DelayedPay.payment.retry.service;

import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import java.time.Clock;
import org.springframework.transaction.support.TransactionOperations;

public class PaymentTimeoutHandler {

    private final PaymentRetryStore store;
    private final UnknownPaymentRetryService retryService;
    private final TransactionOperations transactionOperations;
    private final Clock clock;

    public PaymentTimeoutHandler(
            PaymentRetryStore store,
            UnknownPaymentRetryService retryService,
            TransactionOperations transactionOperations,
            Clock clock) {
        this.store = store;
        this.retryService = retryService;
        this.transactionOperations = transactionOperations;
        this.clock = clock;
    }

    public boolean handleTimeout(String paymentReference, String reason) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }
}