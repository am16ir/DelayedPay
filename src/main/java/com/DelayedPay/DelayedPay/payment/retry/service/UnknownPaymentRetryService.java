package com.DelayedPay.DelayedPay.payment.retry.service;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.domain.state.PaymentStateMachine;
import com.DelayedPay.DelayedPay.payment.retry.adapter.JdbcPaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.command.UnknownPaymentRetryCommand;
import com.DelayedPay.DelayedPay.payment.retry.command.UnknownPaymentRetryCommand.CommandResult;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy.DecisionType;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy.Outcome;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy.RetryAttempt;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy.RetryDecision;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.payment.retry.port.RetrySchedulerPort;
import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentFailedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentResolvedEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public class UnknownPaymentRetryService {

  private static final Logger log = LoggerFactory.getLogger(UnknownPaymentRetryService.class);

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
    Objects.requireNonNull(paymentReference, "paymentReference must not be null");
    Instant runAt = RetryPolicy.scheduledTimeFor(unknownAt, 1);
    scheduler.schedule(paymentReference, 1, runAt, () -> runAttempt(paymentReference, 1));
  }

  public Optional<Outcome> runAttempt(String paymentReference, int expectedAttemptNumber) {
    Objects.requireNonNull(paymentReference, "paymentReference must not be null");
    if (expectedAttemptNumber < 1 || expectedAttemptNumber > RetryPolicy.MAX_ATTEMPTS) {
      return Optional.empty();
    }

    Optional<PaymentRecord> snapshotOpt = store.findByReference(paymentReference);
    if (snapshotOpt.isEmpty()) {
      return Optional.empty();
    }
    PaymentRecord snapshot = snapshotOpt.get();
    if (snapshot.state() != PaymentState.UNKNOWN
        || snapshot.completedRetryAttempts() != expectedAttemptNumber - 1) {
      return Optional.empty();
    }

    // External biller status check strictly outside DB transaction and row locks.
    CommandResult result;
    try {
      result = command.execute(snapshot.paymentReference(), snapshot.billerCode());
    } catch (RuntimeException ex) {
      log.error(
          "Biller status check failed for payment {} on attempt {}",
          paymentReference,
          expectedAttemptNumber,
          ex);
      String message =
          ex.getMessage() == null || ex.getMessage().isBlank()
              ? "Biller status check failed"
              : ex.getMessage();
      result =
          new CommandResult(
              Outcome.STILL_UNKNOWN,
              null,
              "BILLER_ERROR",
              RetryPolicy.truncate(message, RetryPolicy.MAX_REASON_LENGTH));
    }

    CommandResult commandResult = result;
    return transactionOperations.execute(status -> {
      Optional<PaymentRecord> lockedOpt = store.findByReferenceForUpdate(paymentReference);
      if (lockedOpt.isEmpty()) {
        return Optional.empty();
      }
      PaymentRecord locked = lockedOpt.get();
      if (locked.state() != PaymentState.UNKNOWN
          || locked.completedRetryAttempts() != expectedAttemptNumber - 1) {
        return Optional.empty();
      }

      Instant now = clock.instant();
      return Optional.of(
          switch (commandResult.outcome()) {
            case CONFIRMED -> handleConfirmed(locked, commandResult, now, expectedAttemptNumber);
            case REFUSED -> handleRefused(locked, commandResult, now, expectedAttemptNumber);
            case STILL_UNKNOWN ->
                handleStillUnknown(locked, commandResult, now, expectedAttemptNumber);
          });
    });
  }

  @EventListener
  public void onPaymentResolved(PaymentResolvedEvent event) {
    if (event != null && event.paymentReference() != null) {
      scheduler.cancel(event.paymentReference());
    }
  }

  private Outcome handleConfirmed(
      PaymentRecord locked, CommandResult result, Instant now, int expectedAttemptNumber) {
    PaymentState nextState = PaymentStateMachine.of(locked.state()).onBillerConfirmed();
    settlementPort.settleCompleted(locked);
    store.updatePaymentState(
        locked.transactionId(), nextState, result.billerReference(), null, now);
    store.updateTransactionStatus(locked.transactionId(), nextState.name());
    store.recordTransition(
        locked.transactionId(),
        locked.state(),
        nextState,
        JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER,
        RetryPolicy.truncate(
            "Attempt " + expectedAttemptNumber + ": Confirmed by biller on retry",
            RetryPolicy.MAX_REASON_LENGTH),
        now);

    String finalBillerRef =
        result.billerReference() != null ? result.billerReference() : locked.billerReference();
    afterCommit(() -> {
      publishSafely(
          new PaymentCompletedEvent(
              locked.paymentReference(),
              locked.transactionId().toString(),
              locked.billerCode(),
              finalBillerRef,
              locked.customerPhone(),
              locked.principalAmount(),
              locked.feeAmount(),
              locked.totalAmount(),
              now));
      publishSafely(
          new PaymentResolvedEvent(
              locked.paymentReference(), locked.transactionId(), nextState, now));
    });
    return Outcome.CONFIRMED;
  }

  private Outcome handleRefused(
      PaymentRecord locked, CommandResult result, Instant now, int expectedAttemptNumber) {
    PaymentState failedState = PaymentStateMachine.of(locked.state()).onBillerRefused();
    String reasonCode =
        result.errorCode() != null && !result.errorCode().isBlank()
            ? result.errorCode()
            : "BILLER_REFUSED";
    String rawReason =
        result.errorMessage() != null && !result.errorMessage().isBlank()
            ? result.errorMessage()
            : reasonCode;
    String reason = RetryPolicy.truncate(rawReason, RetryPolicy.MAX_REASON_LENGTH);

    settlementPort.settleRefused(locked, reasonCode, reason);
    store.updatePaymentState(
        locked.transactionId(), failedState, result.billerReference(), reason, now);
    store.recordTransition(
        locked.transactionId(),
        locked.state(),
        failedState,
        JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER,
        RetryPolicy.truncate(
            "Attempt " + expectedAttemptNumber + ": " + reason, RetryPolicy.MAX_REASON_LENGTH),
        now);

    if (!store.refundExists(locked.transactionId())) {
      UUID refundTxId = store.insertRefundTransaction(locked, now);
      store.insertRefund(refundTxId, locked.transactionId(), reason, now);
    }

    PaymentState refundedState = PaymentStateMachine.of(failedState).onHoldReleased();
    store.updatePaymentState(
        locked.transactionId(), refundedState, result.billerReference(), reason, now);
    store.updateTransactionStatus(locked.transactionId(), refundedState.name());
    store.recordTransition(
        locked.transactionId(),
        failedState,
        refundedState,
        JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER,
        RetryPolicy.truncate(
            "Attempt "
                + expectedAttemptNumber
                + ": Hold released and refunded after biller refusal",
            RetryPolicy.MAX_REASON_LENGTH),
        now);

    afterCommit(() -> {
      publishSafely(
          new PaymentFailedEvent(
              locked.paymentReference(),
              locked.transactionId().toString(),
              locked.billerCode(),
              locked.customerPhone(),
              locked.totalAmount(),
              reason,
              now));
      publishSafely(
          new PaymentResolvedEvent(
              locked.paymentReference(), locked.transactionId(), refundedState, now));
    });
    return Outcome.REFUSED;
  }

  private Outcome handleStillUnknown(
      PaymentRecord locked, CommandResult result, Instant now, int expectedAttemptNumber) {
    String rawReason =
        result.errorMessage() != null && !result.errorMessage().isBlank()
            ? result.errorMessage()
            : (result.errorCode() != null && !result.errorCode().isBlank()
                ? result.errorCode()
                : "Still unknown after retry check");
    String reason = RetryPolicy.truncate(rawReason, RetryPolicy.MAX_REASON_LENGTH);

    store.recordTransition(
        locked.transactionId(),
        PaymentState.UNKNOWN,
        PaymentState.UNKNOWN,
        JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER,
        RetryPolicy.truncate(
            "Attempt " + expectedAttemptNumber + ": " + reason, RetryPolicy.MAX_REASON_LENGTH),
        now);

    int newCompletedAttempts = locked.completedRetryAttempts() + 1;
    Instant unknownAt = locked.unknownAt() != null ? locked.unknownAt() : now;
    RetryDecision decision =
        RetryPolicy.decideNext(newCompletedAttempts, unknownAt, now, PaymentState.UNKNOWN);

    if (decision.type() == DecisionType.SCHEDULE_NEXT) {
      RetryAttempt next = decision.nextAttempt();
      afterCommit(() ->
          scheduler.schedule(
              locked.paymentReference(),
              next.attemptNumber(),
              next.scheduledAt(),
              () -> runAttempt(locked.paymentReference(), next.attemptNumber())));
    } else if (decision.type() == DecisionType.EXHAUSTED) {
      log.warn(
          "Retry attempts exhausted for payment {}; keeping state UNKNOWN with active hold for reconciliation",
          locked.paymentReference());
    }
    return Outcome.STILL_UNKNOWN;
  }

  private void afterCommit(Runnable action) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              action.run();
            }
          });
    } else {
      log.warn("No active transaction synchronization; skipping post-commit action");
    }
  }

  private void publishSafely(Object event) {
    try {
      eventPublisher.publishEvent(event);
    } catch (RuntimeException ex) {
      log.error(
          "Failed to publish event {}: {}", event.getClass().getSimpleName(), ex.getMessage(), ex);
    }
  }
}
