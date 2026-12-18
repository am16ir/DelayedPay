package com.DelayedPay.DelayedPay.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentFailedEvent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class DefaultAsyncBillerCallbackHandlerTest {

  private static final String BILLER_CODE = "TOPUPNET";
  private static final String PAYMENT_REFERENCE = "PAY-TOP-1234";
  private static final String CUSTOMER_PHONE = "01012345678";
  private static final UUID TRANSACTION_ID =
      UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
  private static final UUID ACCOUNT_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
  private static final UUID REFUND_ID = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");
  private static final BigDecimal PRINCIPAL = new BigDecimal("100.00");
  private static final BigDecimal FEE = new BigDecimal("2.50");
  private static final BigDecimal TOTAL = new BigDecimal("102.50");
  private static final Instant NOW = Instant.parse("2026-12-18T11:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void completedCallbackFromSentToBillerSettlesAndPublishesEvent() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.SENT_TO_BILLER);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));

    fixture.handler.onCallbackProcessed(
        BILLER_CODE, payload(), new BillerPaymentResponse("COMPLETED", "TOPUP-TX-1", null, null));

    verify(fixture.store).findByReferenceForUpdate(PAYMENT_REFERENCE);
    verify(fixture.settlementPort).settleCompleted(payment);
    verify(fixture.store)
        .updatePaymentState(TRANSACTION_ID, PaymentState.COMPLETED, "TOPUP-TX-1", null, NOW);
    verify(fixture.store).updateTransactionStatus(TRANSACTION_ID, "COMPLETED");
    verify(fixture.store)
        .recordTransition(
            TRANSACTION_ID,
            PaymentState.SENT_TO_BILLER,
            PaymentState.COMPLETED,
            "BILLER_CALLBACK",
            "Biller callback confirmed payment",
            NOW);
    verify(fixture.settlementPort, never()).settleRefused(any(), anyString(), anyString());
    verify(fixture.store, never()).refundExists(any());
    verify(fixture.store, never()).insertRefundTransaction(any(), any());
    verify(fixture.store, never()).insertRefund(any(), any(), any(), any());

    ArgumentCaptor<PaymentCompletedEvent> eventCaptor =
        ArgumentCaptor.forClass(PaymentCompletedEvent.class);
    verify(fixture.eventPublisher).publishEvent(eventCaptor.capture());
    PaymentCompletedEvent event = eventCaptor.getValue();
    assertEquals(PAYMENT_REFERENCE, event.paymentReference());
    assertEquals(TRANSACTION_ID.toString(), event.transactionId());
    assertEquals(BILLER_CODE, event.billerCode());
    assertEquals("TOPUP-TX-1", event.billerReference());
    assertEquals(CUSTOMER_PHONE, event.customerPhone());
    assertEquals(PRINCIPAL, event.principalAmount());
    assertEquals(FEE, event.feeAmount());
    assertEquals(TOTAL, event.totalAmount());
    assertEquals(NOW, event.occurredAtUtc());
    verify(fixture.eventPublisher, never()).publishEvent(any(PaymentFailedEvent.class));
  }

  @Test
  void failedCallbackFromSentToBillerReleasesHoldRefundsAndPublishesEvent() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.SENT_TO_BILLER);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));
    when(fixture.store.refundExists(TRANSACTION_ID)).thenReturn(false);
    when(fixture.store.insertRefundTransaction(payment, NOW)).thenReturn(REFUND_ID);

    fixture.handler.onCallbackProcessed(
        BILLER_CODE,
        payload(),
        new BillerPaymentResponse("FAILED", "TOPUP-FAIL-1", "TOPUP_FAILED", "No credit"));

    verify(fixture.settlementPort).settleRefused(payment, "TOPUP_FAILED", "No credit");
    verify(fixture.store)
        .updatePaymentState(TRANSACTION_ID, PaymentState.FAILED, "TOPUP-FAIL-1", "No credit", NOW);
    verify(fixture.store)
        .recordTransition(
            TRANSACTION_ID,
            PaymentState.SENT_TO_BILLER,
            PaymentState.FAILED,
            "BILLER_CALLBACK",
            "Biller callback refused: No credit",
            NOW);
    verify(fixture.store).refundExists(TRANSACTION_ID);
    verify(fixture.store).insertRefundTransaction(payment, NOW);
    verify(fixture.store).insertRefund(REFUND_ID, TRANSACTION_ID, "No credit", NOW);
    verify(fixture.store)
        .updatePaymentState(
            TRANSACTION_ID, PaymentState.REFUNDED, "TOPUP-FAIL-1", "No credit", NOW);
    verify(fixture.store).updateTransactionStatus(TRANSACTION_ID, "REFUNDED");
    verify(fixture.store)
        .recordTransition(
            TRANSACTION_ID,
            PaymentState.FAILED,
            PaymentState.REFUNDED,
            "BILLER_CALLBACK",
            "Hold released and refunded after biller callback refusal",
            NOW);
    verify(fixture.settlementPort, never()).settleCompleted(any());

    ArgumentCaptor<PaymentFailedEvent> eventCaptor =
        ArgumentCaptor.forClass(PaymentFailedEvent.class);
    verify(fixture.eventPublisher).publishEvent(eventCaptor.capture());
    PaymentFailedEvent event = eventCaptor.getValue();
    assertEquals(PAYMENT_REFERENCE, event.paymentReference());
    assertEquals(TRANSACTION_ID.toString(), event.transactionId());
    assertEquals(BILLER_CODE, event.billerCode());
    assertEquals(CUSTOMER_PHONE, event.customerPhone());
    assertEquals(TOTAL, event.totalAmount());
    assertEquals("No credit", event.failureReason());
    assertEquals(NOW, event.occurredAtUtc());
    verify(fixture.eventPublisher, never()).publishEvent(any(PaymentCompletedEvent.class));
  }

  @Test
  void completedCallbackFromUnknownCompletesPayment() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.UNKNOWN);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));

    fixture.handler.onCallbackProcessed(
        BILLER_CODE,
        payload(),
        new BillerPaymentResponse("COMPLETED", "TOPUP-TX-UNKNOWN", null, null));

    verify(fixture.settlementPort).settleCompleted(payment);
    verify(fixture.store)
        .updatePaymentState(TRANSACTION_ID, PaymentState.COMPLETED, "TOPUP-TX-UNKNOWN", null, NOW);
    verify(fixture.store).updateTransactionStatus(TRANSACTION_ID, "COMPLETED");
    verify(fixture.store)
        .recordTransition(
            TRANSACTION_ID,
            PaymentState.UNKNOWN,
            PaymentState.COMPLETED,
            "BILLER_CALLBACK",
            "Biller callback confirmed payment",
            NOW);
    verify(fixture.eventPublisher).publishEvent(any(PaymentCompletedEvent.class));
  }

  @Test
  void failedCallbackFromUnknownRefundsPayment() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.UNKNOWN);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));
    when(fixture.store.refundExists(TRANSACTION_ID)).thenReturn(false);
    when(fixture.store.insertRefundTransaction(payment, NOW)).thenReturn(REFUND_ID);

    fixture.handler.onCallbackProcessed(
        BILLER_CODE,
        payload(),
        new BillerPaymentResponse("FAILED", "TOPUP-FAIL-UNKNOWN", "TOPUP_FAILED", "Rejected"));

    verify(fixture.settlementPort).settleRefused(payment, "TOPUP_FAILED", "Rejected");
    verify(fixture.store)
        .updatePaymentState(
            TRANSACTION_ID, PaymentState.FAILED, "TOPUP-FAIL-UNKNOWN", "Rejected", NOW);
    verify(fixture.store)
        .recordTransition(
            TRANSACTION_ID,
            PaymentState.UNKNOWN,
            PaymentState.FAILED,
            "BILLER_CALLBACK",
            "Biller callback refused: Rejected",
            NOW);
    verify(fixture.store).insertRefund(REFUND_ID, TRANSACTION_ID, "Rejected", NOW);
    verify(fixture.store)
        .updatePaymentState(
            TRANSACTION_ID, PaymentState.REFUNDED, "TOPUP-FAIL-UNKNOWN", "Rejected", NOW);
    verify(fixture.store).updateTransactionStatus(TRANSACTION_ID, "REFUNDED");
    verify(fixture.eventPublisher).publishEvent(any(PaymentFailedEvent.class));
  }

  @Test
  void failedCallbackWhenRefundAlreadyExistsDoesNotInsertDuplicateRefund() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.SENT_TO_BILLER);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));
    when(fixture.store.refundExists(TRANSACTION_ID)).thenReturn(true);

    fixture.handler.onCallbackProcessed(
        BILLER_CODE,
        payload(),
        new BillerPaymentResponse("FAILED", "TOPUP-FAIL-1", "TOPUP_FAILED", "No credit"));

    verify(fixture.store).refundExists(TRANSACTION_ID);
    verify(fixture.store, never()).insertRefundTransaction(any(), any());
    verify(fixture.store, never()).insertRefund(any(), any(), any(), any());
    verify(fixture.store)
        .updatePaymentState(
            TRANSACTION_ID, PaymentState.REFUNDED, "TOPUP-FAIL-1", "No credit", NOW);
    verify(fixture.eventPublisher).publishEvent(any(PaymentFailedEvent.class));
  }

  @Test
  void duplicateCallbackWhenAlreadyCompletedIsNoOp() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.COMPLETED);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));

    fixture.handler.onCallbackProcessed(
        BILLER_CODE, payload(), new BillerPaymentResponse("COMPLETED", "TOPUP-TX-1", null, null));

    verify(fixture.store).findByReferenceForUpdate(PAYMENT_REFERENCE);
    verifyNoMoreInteractions(fixture.store);
    verifyNoInteractions(fixture.settlementPort, fixture.eventPublisher);
  }

  @Test
  void duplicateCallbackWhenAlreadyRefundedIsNoOp() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.REFUNDED);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));

    fixture.handler.onCallbackProcessed(
        BILLER_CODE,
        payload(),
        new BillerPaymentResponse("FAILED", "TOPUP-FAIL-1", "TOPUP_FAILED", "No credit"));

    verify(fixture.store).findByReferenceForUpdate(PAYMENT_REFERENCE);
    verifyNoMoreInteractions(fixture.store);
    verifyNoInteractions(fixture.settlementPort, fixture.eventPublisher);
  }

  @Test
  void callbackForUnknownPaymentReferenceIsNoOp() {
    Fixture fixture = new Fixture();
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE)).thenReturn(Optional.empty());

    fixture.handler.onCallbackProcessed(
        BILLER_CODE, payload(), new BillerPaymentResponse("COMPLETED", "TOPUP-TX-1", null, null));

    verify(fixture.store).findByReferenceForUpdate(PAYMENT_REFERENCE);
    verifyNoMoreInteractions(fixture.store);
    verifyNoInteractions(fixture.settlementPort, fixture.eventPublisher);
  }

  @Test
  void inconclusiveCallbackStatusIsIgnoredWithoutStateChange() {
    Fixture fixture = new Fixture();

    fixture.handler.onCallbackProcessed(
        BILLER_CODE,
        payload(),
        new BillerPaymentResponse(
            "UNKNOWN", "CALLBACK-1", "INVALID_CALLBACK_STATUS", "Unrecognized status"));

    verifyNoInteractions(fixture.store, fixture.settlementPort, fixture.eventPublisher);
  }

  @Test
  void callbackForUnexpectedNonTerminalStateIsNoOp() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.INITIATED);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));

    fixture.handler.onCallbackProcessed(
        BILLER_CODE, payload(), new BillerPaymentResponse("COMPLETED", "TOPUP-TX-1", null, null));

    verify(fixture.store).findByReferenceForUpdate(PAYMENT_REFERENCE);
    verifyNoMoreInteractions(fixture.store);
    verifyNoInteractions(fixture.settlementPort, fixture.eventPublisher);
  }

  @Test
  void completedCallbackFallsBackToStoredBillerReferenceWhenCallbackHasNone() {
    Fixture fixture = new Fixture();
    PaymentRecord payment = payment(PaymentState.SENT_TO_BILLER);
    when(fixture.store.findByReferenceForUpdate(PAYMENT_REFERENCE))
        .thenReturn(Optional.of(payment));

    fixture.handler.onCallbackProcessed(
        BILLER_CODE, payload(), new BillerPaymentResponse("COMPLETED", null, null, null));

    verify(fixture.store)
        .updatePaymentState(TRANSACTION_ID, PaymentState.COMPLETED, "STORED-BILLER-REF", null, NOW);
    ArgumentCaptor<PaymentCompletedEvent> eventCaptor =
        ArgumentCaptor.forClass(PaymentCompletedEvent.class);
    verify(fixture.eventPublisher).publishEvent(eventCaptor.capture());
    assertEquals("STORED-BILLER-REF", eventCaptor.getValue().billerReference());
  }

  private static BillerCallbackPayload payload() {
    return new BillerCallbackPayload("CALLBACK-1", PAYMENT_REFERENCE, "success", null);
  }

  private static PaymentRecord payment(PaymentState state) {
    return new PaymentRecord(
        TRANSACTION_ID,
        ACCOUNT_ID,
        "WALLET",
        BILLER_CODE,
        PAYMENT_REFERENCE,
        CUSTOMER_PHONE,
        "STORED-BILLER-REF",
        PRINCIPAL,
        FEE,
        TOTAL,
        state,
        null,
        0);
  }

  private static final class Fixture {

    private final PaymentRetryStore store = mock(PaymentRetryStore.class);
    private final PaymentSettlementPort settlementPort = mock(PaymentSettlementPort.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final DefaultAsyncBillerCallbackHandler handler =
        new DefaultAsyncBillerCallbackHandler(
            store, settlementPort, committingTransaction(), eventPublisher, CLOCK);
  }

  private static TransactionOperations committingTransaction() {
    return new TransactionOperations() {
      @Override
      public <T> T execute(TransactionCallback<T> action) {
        TransactionSynchronizationManager.initSynchronization();
        try {
          T result = action.doInTransaction(new SimpleTransactionStatus());
          List<TransactionSynchronization> syncs =
              List.copyOf(TransactionSynchronizationManager.getSynchronizations());
          syncs.forEach(TransactionSynchronization::afterCommit);
          syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
          return result;
        } finally {
          TransactionSynchronizationManager.clearSynchronization();
        }
      }
    };
  }
}
