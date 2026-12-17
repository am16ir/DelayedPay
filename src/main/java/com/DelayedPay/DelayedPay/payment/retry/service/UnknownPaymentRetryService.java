package com.DelayedPay.DelayedPay.payment.retry.service;

import com.DelayedPay.DelayedPay.payment.retry.command.UnknownPaymentRetryCommand;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.payment.retry.port.RetrySchedulerPort;
import com.DelayedPay.DelayedPay.shared.events.PaymentResolvedEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.support.TransactionOperations;

public class UnknownPaymentRetryService {

    private final PaymentRetryStore store;
    private final UnknownPaymentRetryCommand command;
    private final PaymentSettlementPort settlementPort;
    private final RetrySchedulerPort scheduler;
    private final TransactionOperations transactionOperations;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public UnknownPaymentRetryService(
            PaymentRetryStore store,
            UnknownPaymentRetryCommand command,
            PaymentSettlementPort settlementPort,
            RetrySchedulerPort scheduler,
            TransactionOperations transactionOperations,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.store = store;
        this.command = command;
        this.settlementPort = settlementPort;
        this.scheduler = scheduler;
        this.transactionOperations = transactionOperations;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public void scheduleFirstAttempt(String paymentReference, Instant unknownAt) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    public Optional<RetryPolicy.Outcome> runAttempt(
            String paymentReference, int expectedAttemptNumber) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @EventListener
    public void onPaymentResolved(PaymentResolvedEvent event) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }
}