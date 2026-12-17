package com.DelayedPay.DelayedPay.payment.retry.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.retry.adapter.JdbcPaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class PaymentTimeoutHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-17T20:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void handleTimeout_movesSentToBillerToUnknownAndSchedulesAfterCommitOnly() {
        PaymentRetryStore store = mock(PaymentRetryStore.class);
        UnknownPaymentRetryService retryService = mock(UnknownPaymentRetryService.class);
        PaymentRecord payment = payment(PaymentState.SENT_TO_BILLER);
        when(store.findByReferenceForUpdate("PAY-300")).thenReturn(Optional.of(payment));

        AtomicBoolean scheduledBeforeCommit = new AtomicBoolean(false);
        AtomicBoolean committed = new AtomicBoolean(false);
        doAnswer(
                inv -> {
                    if (!committed.get()) {
                        scheduledBeforeCommit.set(true);
                    }
                    return null;
                })
                .when(retryService)
                .scheduleFirstAttempt("PAY-300", NOW);

        PaymentTimeoutHandler handler =
                new PaymentTimeoutHandler(store, retryService, fakeTx(true, committed), FIXED_CLOCK);

        assertTrue(handler.handleTimeout("PAY-300", "t".repeat(600)));

        assertFalse(scheduledBeforeCommit.get());
        verify(store)
                .updatePaymentState(
                        eq(payment.transactionId()),
                        eq(PaymentState.UNKNOWN),
                        isNull(),
                        argThat(r -> r != null && r.length() <= RetryPolicy.MAX_REASON_LENGTH),
                        eq(NOW));
        verify(store)
                .recordTransition(
                        eq(payment.transactionId()),
                        eq(PaymentState.SENT_TO_BILLER),
                        eq(PaymentState.UNKNOWN),
                        eq(JdbcPaymentRetryStore.TRIGGER_BILLER_TIMEOUT),
                        argThat(r -> r != null && r.length() <= RetryPolicy.MAX_REASON_LENGTH),
                        eq(NOW));
        verify(store, never()).insertRefundTransaction(any(), any());
        verify(store, never()).insertRefund(any(), any(), any(), any());
        verify(retryService).scheduleFirstAttempt("PAY-300", NOW);
    }

    @Test
    void handleTimeout_onRollback_doesNotScheduleFirstAttempt() {
        PaymentRetryStore store = mock(PaymentRetryStore.class);
        UnknownPaymentRetryService retryService = mock(UnknownPaymentRetryService.class);
        PaymentRecord payment = payment(PaymentState.SENT_TO_BILLER);
        when(store.findByReferenceForUpdate("PAY-300")).thenReturn(Optional.of(payment));

        PaymentTimeoutHandler handler =
                new PaymentTimeoutHandler(
                        store, retryService, fakeTx(false, new AtomicBoolean()), FIXED_CLOCK);

        assertTrue(handler.handleTimeout("PAY-300", "biller timeout"));
        verifyNoInteractions(retryService);
    }

    @Test
    void handleTimeout_ignoresNonSentToBillerState() {
        PaymentRetryStore store = mock(PaymentRetryStore.class);
        UnknownPaymentRetryService retryService = mock(UnknownPaymentRetryService.class);
        when(store.findByReferenceForUpdate("PAY-300"))
                .thenReturn(Optional.of(payment(PaymentState.COMPLETED)));

        PaymentTimeoutHandler handler =
                new PaymentTimeoutHandler(
                        store, retryService, fakeTx(true, new AtomicBoolean()), FIXED_CLOCK);

        assertFalse(handler.handleTimeout("PAY-300", "biller timeout"));
        verify(store, never()).updatePaymentState(any(), any(), any(), any(), any());
        verifyNoInteractions(retryService);
    }

    private static PaymentRecord payment(PaymentState state) {
        return new PaymentRecord(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "WALLET",
                "ELECTROCO",
                "PAY-300",
                "01012345678",
                null,
                new BigDecimal("100.00"),
                new BigDecimal("5.00"),
                new BigDecimal("105.00"),
                state,
                null,
                0);
    }

    private static TransactionOperations fakeTx(boolean commit, AtomicBoolean committedFlag) {
        return new TransactionOperations() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                TransactionSynchronizationManager.initSynchronization();
                try {
                    T result = action.doInTransaction(new SimpleTransactionStatus());
                    List<TransactionSynchronization> syncs =
                            List.copyOf(TransactionSynchronizationManager.getSynchronizations());
                    if (commit) {
                        committedFlag.set(true);
                        syncs.forEach(TransactionSynchronization::afterCommit);
                        syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
                    } else {
                        syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
                    }
                    return result;
                } finally {
                    TransactionSynchronizationManager.clearSynchronization();
                }
            }
        };
    }
}