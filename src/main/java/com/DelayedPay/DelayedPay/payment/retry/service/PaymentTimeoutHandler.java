package com.DelayedPay.DelayedPay.payment.retry.service;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.domain.state.PaymentStateMachine;
import com.DelayedPay.DelayedPay.payment.retry.adapter.JdbcPaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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
    Objects.requireNonNull(paymentReference, "paymentReference must not be null");

    Boolean transitioned =
        transactionOperations.execute(status -> {
          Optional<PaymentRecord> lockedOpt = store.findByReferenceForUpdate(paymentReference);
          if (lockedOpt.isEmpty()) {
            return false;
          }
          PaymentRecord locked = lockedOpt.get();
          if (locked.state() != PaymentState.SENT_TO_BILLER) {
            return false;
          }

          Instant now = clock.instant();
          PaymentState nextState = PaymentStateMachine.of(locked.state()).onTimeout();
          String safeReason =
              RetryPolicy.truncate(
                  reason == null || reason.isBlank() ? "Biller call timed out" : reason,
                  RetryPolicy.MAX_REASON_LENGTH);

          store.updatePaymentState(locked.transactionId(), nextState, null, safeReason, now);
          store.recordTransition(
              locked.transactionId(),
              locked.state(),
              nextState,
              JdbcPaymentRetryStore.TRIGGER_BILLER_TIMEOUT,
              safeReason,
              now);

          if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                  @Override
                  public void afterCommit() {
                    retryService.scheduleFirstAttempt(locked.paymentReference(), now);
                  }
                });
          }
          return true;
        });
    return Boolean.TRUE.equals(transitioned);
  }
}
