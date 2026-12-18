package com.DelayedPay.DelayedPay.payment.service;

import com.DelayedPay.DelayedPay.accounts.domain.TransactionStatus;
import com.DelayedPay.DelayedPay.billerintegration.controllers.AsyncBillerCallbackHandler;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.domain.state.PaymentStateMachine;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentFailedEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class DefaultAsyncBillerCallbackHandler implements AsyncBillerCallbackHandler {

  private static final Logger log =
      LoggerFactory.getLogger(DefaultAsyncBillerCallbackHandler.class);
  private static final String TRIGGER_CALLBACK = "BILLER_CALLBACK";
  private static final String DEFAULT_REFUSAL_CODE = "BILLER_REFUSED";

  private final PaymentRetryStore paymentRetryStore;
  private final PaymentSettlementPort paymentSettlementPort;
  private final TransactionOperations transactionOperations;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public DefaultAsyncBillerCallbackHandler(
      PaymentRetryStore paymentRetryStore,
      PaymentSettlementPort paymentSettlementPort,
      TransactionOperations transactionOperations,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.paymentRetryStore = paymentRetryStore;
    this.paymentSettlementPort = paymentSettlementPort;
    this.transactionOperations = transactionOperations;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  @Override
  public void onCallbackProcessed(
      String billerCode, BillerCallbackPayload payload, BillerPaymentResponse normalizedResult) {
    if (payload == null
        || payload.paymentReference() == null
        || payload.paymentReference().isBlank()) {
      log.warn("Ignoring callback without payment reference for biller {}", billerCode);
      return;
    }
    String paymentReference = payload.paymentReference().trim();
    if (normalizedResult == null
        || normalizedResult.status() == null
        || normalizedResult.status().isBlank()) {
      log.warn("Ignoring callback without normalized status for payment {}", paymentReference);
      return;
    }

    String normalizedStatus = normalizedResult.status().trim().toUpperCase(Locale.ROOT);
    if (!"COMPLETED".equals(normalizedStatus) && !"FAILED".equals(normalizedStatus)) {
      log.warn(
          "Ignoring inconclusive callback status {} for payment {}",
          normalizedResult.status(),
          paymentReference);
      return;
    }

    transactionOperations.execute(status -> {
      Optional<PaymentRecord> lockedOpt =
          paymentRetryStore.findByReferenceForUpdate(paymentReference);
      if (lockedOpt.isEmpty()) {
        log.warn("Ignoring callback for unknown payment reference {}", paymentReference);
        return null;
      }
      PaymentRecord locked = lockedOpt.get();
      if (locked.state() != PaymentState.SENT_TO_BILLER && locked.state() != PaymentState.UNKNOWN) {
        log.info(
            "Ignoring duplicate or conflicting callback for payment {} in state {}",
            paymentReference,
            locked.state());
        return null;
      }

      if ("COMPLETED".equals(normalizedStatus)) {
        completeFromCallback(locked, normalizedResult);
      } else {
        failFromCallback(locked, normalizedResult);
      }
      return null;
    });
  }

  private void completeFromCallback(PaymentRecord locked, BillerPaymentResponse response) {
    Instant now = clock.instant();
    PaymentState nextState = PaymentStateMachine.of(locked.state()).onBillerConfirmed();
    String billerReference =
        response.billerReference() != null ? response.billerReference() : locked.billerReference();

    paymentSettlementPort.settleCompleted(locked);
    paymentRetryStore.updatePaymentState(
        locked.transactionId(), nextState, billerReference, null, now);
    paymentRetryStore.updateTransactionStatus(
        locked.transactionId(), TransactionStatus.COMPLETED.name());
    paymentRetryStore.recordTransition(
        locked.transactionId(),
        locked.state(),
        nextState,
        TRIGGER_CALLBACK,
        "Biller callback confirmed payment",
        now);

    afterCommit(() ->
        publishSafely(
            new PaymentCompletedEvent(
                locked.paymentReference(),
                locked.transactionId().toString(),
                locked.billerCode(),
                billerReference,
                locked.customerPhone(),
                locked.principalAmount(),
                locked.feeAmount(),
                locked.totalAmount(),
                now)));
  }

  private void failFromCallback(PaymentRecord locked, BillerPaymentResponse response) {
    Instant now = clock.instant();
    PaymentState failedState = PaymentStateMachine.of(locked.state()).onBillerRefused();
    String reasonCode =
        response.errorCode() != null && !response.errorCode().isBlank()
            ? response.errorCode()
            : DEFAULT_REFUSAL_CODE;
    String rawReason =
        response.errorMessage() != null && !response.errorMessage().isBlank()
            ? response.errorMessage()
            : reasonCode;
    String reason = RetryPolicy.truncate(rawReason, RetryPolicy.MAX_REASON_LENGTH);
    String billerReference =
        response.billerReference() != null ? response.billerReference() : locked.billerReference();

    paymentSettlementPort.settleRefused(locked, reasonCode, reason);
    paymentRetryStore.updatePaymentState(
        locked.transactionId(), failedState, billerReference, reason, now);
    paymentRetryStore.recordTransition(
        locked.transactionId(),
        locked.state(),
        failedState,
        TRIGGER_CALLBACK,
        "Biller callback refused: " + reason,
        now);

    if (!paymentRetryStore.refundExists(locked.transactionId())) {
      UUID refundTransactionId = paymentRetryStore.insertRefundTransaction(locked, now);
      paymentRetryStore.insertRefund(refundTransactionId, locked.transactionId(), reason, now);
    }

    PaymentState refundedState = PaymentStateMachine.of(failedState).onHoldReleased();
    paymentRetryStore.updatePaymentState(
        locked.transactionId(), refundedState, billerReference, reason, now);
    paymentRetryStore.updateTransactionStatus(
        locked.transactionId(), TransactionStatus.REFUNDED.name());
    paymentRetryStore.recordTransition(
        locked.transactionId(),
        failedState,
        refundedState,
        TRIGGER_CALLBACK,
        "Hold released and refunded after biller callback refusal",
        now);

    afterCommit(() ->
        publishSafely(
            new PaymentFailedEvent(
                locked.paymentReference(),
                locked.transactionId().toString(),
                locked.billerCode(),
                locked.customerPhone(),
                locked.totalAmount(),
                reason,
                now)));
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
      action.run();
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
