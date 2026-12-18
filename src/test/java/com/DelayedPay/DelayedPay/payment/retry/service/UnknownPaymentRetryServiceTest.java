package com.DelayedPay.DelayedPay.payment.retry.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.retry.adapter.JdbcPaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.command.CheckBillerStatusCommand;
import com.DelayedPay.DelayedPay.payment.retry.command.UnknownPaymentRetryCommand;
import com.DelayedPay.DelayedPay.payment.retry.command.UnknownPaymentRetryCommand.CommandResult;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy.Outcome;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.payment.retry.port.RetrySchedulerPort;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentFailedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentResolvedEvent;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class UnknownPaymentRetryServiceTest {

  private static final Instant UNKNOWN_AT = Instant.parse("2026-12-17T20:00:00Z");

  @Test
  void checkBillerStatusCommand_callsAdapterThroughTimeoutGuardAndClassifiesAwaitingCallback() {
    BillerAdapterFactory factory = mock(BillerAdapterFactory.class);
    BillerAdapter adapter = mock(BillerAdapter.class);
    when(factory.getAdapter("TOPUPNET")).thenReturn(adapter);
    when(adapter.checkStatus("PAY-400"))
        .thenReturn(
            new BillerPaymentResponse("SENT_TO_BILLER", null, "AWAITING_CALLBACK", "waiting"));

    BillerCallTimeoutGuard guard = new BillerCallTimeoutGuard(Duration.ofSeconds(1), 2);
    try {
      CheckBillerStatusCommand command = new CheckBillerStatusCommand(factory, guard);
      CommandResult result = command.execute("PAY-400", "TOPUPNET");

      assertEquals(Outcome.STILL_UNKNOWN, result.outcome());
      assertEquals("AWAITING_CALLBACK", result.errorCode());
      verify(adapter).checkStatus("PAY-400");
    } finally {
      guard.destroy();
    }
  }

  @Test
  void checkBillerStatusCommand_convertsAdapterFactoryFailureToBillerError() {
    BillerAdapterFactory factory = mock(BillerAdapterFactory.class);
    when(factory.getAdapter("TOPUPNET")).thenThrow(new IllegalStateException("unsupported biller"));

    BillerCallTimeoutGuard guard = new BillerCallTimeoutGuard(Duration.ofSeconds(1), 2);
    try {
      CheckBillerStatusCommand command = new CheckBillerStatusCommand(factory, guard);
      CommandResult result = command.execute("PAY-400", "TOPUPNET");

      assertEquals(Outcome.STILL_UNKNOWN, result.outcome());
      assertEquals("BILLER_ERROR", result.errorCode());
      assertEquals("unsupported biller", result.errorMessage());
    } finally {
      guard.destroy();
    }
  }

  @Test
  void scheduleFirstAttempt_schedulesAtUnknownAtPlus1Minute() {
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    UnknownPaymentRetryService service =
        service(
            mock(PaymentRetryStore.class),
            mock(UnknownPaymentRetryCommand.class),
            mock(PaymentSettlementPort.class),
            scheduler,
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            mock(ApplicationEventPublisher.class),
            UNKNOWN_AT);

    service.scheduleFirstAttempt("PAY-400", UNKNOWN_AT);

    verify(scheduler)
        .schedule(
            eq("PAY-400"), eq(1), eq(UNKNOWN_AT.plus(Duration.ofMinutes(1))), any(Runnable.class));
  }

  @Test
  void runAttempt_stillUnknown_runsOutsideTxAndChainsAttempt2At5mAndAttempt3At15mAfterCommit() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    UnknownPaymentRetryCommand command = mock(UnknownPaymentRetryCommand.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    AtomicBoolean inTx = new AtomicBoolean(false);
    AtomicBoolean committed = new AtomicBoolean(false);
    AtomicBoolean scheduledBeforeCommit = new AtomicBoolean(false);

    PaymentRecord attempt1Payment = payment(PaymentState.UNKNOWN, 0);
    when(store.findByReference("PAY-400")).thenReturn(Optional.of(attempt1Payment));
    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(attempt1Payment));
    when(command.execute("PAY-400", "ELECTROCO"))
        .thenAnswer(inv -> {
          assertFalse(inTx.get(), "Biller checkStatus must run outside DB transaction");
          return new CommandResult(Outcome.STILL_UNKNOWN, null, "PENDING", "still waiting");
        });
    doAnswer(
            inv -> {
              if (!committed.get()) {
                scheduledBeforeCommit.set(true);
              }
              return null;
            })
        .when(scheduler)
        .schedule(anyString(), eq(2), any(Instant.class), any(Runnable.class));

    UnknownPaymentRetryService service1 =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(inTx, committed),
            events,
            UNKNOWN_AT.plus(Duration.ofMinutes(1)));

    assertEquals(Optional.of(Outcome.STILL_UNKNOWN), service1.runAttempt("PAY-400", 1));
    assertFalse(scheduledBeforeCommit.get());
    verify(store)
        .recordTransition(
            eq(attempt1Payment.transactionId()),
            eq(PaymentState.UNKNOWN),
            eq(PaymentState.UNKNOWN),
            eq(JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER),
            anyString(),
            eq(UNKNOWN_AT.plus(Duration.ofMinutes(1))));
    verify(scheduler)
        .schedule(
            eq("PAY-400"), eq(2), eq(UNKNOWN_AT.plus(Duration.ofMinutes(5))), any(Runnable.class));

    PaymentRecord attempt2Payment =
        new PaymentRecord(
            attempt1Payment.transactionId(),
            attempt1Payment.accountId(),
            attempt1Payment.accountType(),
            attempt1Payment.billerCode(),
            attempt1Payment.paymentReference(),
            attempt1Payment.customerPhone(),
            attempt1Payment.billerReference(),
            attempt1Payment.principalAmount(),
            attempt1Payment.feeAmount(),
            attempt1Payment.totalAmount(),
            PaymentState.UNKNOWN,
            UNKNOWN_AT,
            1);
    when(store.findByReference("PAY-400")).thenReturn(Optional.of(attempt2Payment));
    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(attempt2Payment));

    UnknownPaymentRetryService service2 =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            events,
            UNKNOWN_AT.plus(Duration.ofMinutes(5)));

    assertEquals(Optional.of(Outcome.STILL_UNKNOWN), service2.runAttempt("PAY-400", 2));
    verify(scheduler)
        .schedule(
            eq("PAY-400"), eq(3), eq(UNKNOWN_AT.plus(Duration.ofMinutes(15))), any(Runnable.class));
    verifyNoInteractions(settlement, events);
  }

  @Test
  void runAttempt_commandThrows_recordsAttemptAndSchedulesNextAfterCommit() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    UnknownPaymentRetryCommand command = mock(UnknownPaymentRetryCommand.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    AtomicBoolean committed = new AtomicBoolean(false);
    AtomicBoolean scheduledBeforeCommit = new AtomicBoolean(false);
    PaymentRecord attempt1Payment = payment(PaymentState.UNKNOWN, 0);

    when(store.findByReference("PAY-400")).thenReturn(Optional.of(attempt1Payment));
    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(attempt1Payment));
    when(command.execute("PAY-400", "ELECTROCO"))
        .thenThrow(new RuntimeException("biller unavailable"));
    doAnswer(
            inv -> {
              if (!committed.get()) {
                scheduledBeforeCommit.set(true);
              }
              return null;
            })
        .when(scheduler)
        .schedule(anyString(), eq(2), any(Instant.class), any(Runnable.class));

    UnknownPaymentRetryService service =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(new AtomicBoolean(), committed),
            events,
            UNKNOWN_AT.plus(Duration.ofMinutes(1)));

    assertEquals(Optional.of(Outcome.STILL_UNKNOWN), service.runAttempt("PAY-400", 1));
    assertFalse(scheduledBeforeCommit.get());
    verify(store)
        .recordTransition(
            eq(attempt1Payment.transactionId()),
            eq(PaymentState.UNKNOWN),
            eq(PaymentState.UNKNOWN),
            eq(JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER),
            eq("Attempt 1: biller unavailable"),
            eq(UNKNOWN_AT.plus(Duration.ofMinutes(1))));
    verify(scheduler)
        .schedule(
            eq("PAY-400"), eq(2), eq(UNKNOWN_AT.plus(Duration.ofMinutes(5))), any(Runnable.class));
    verifyNoInteractions(settlement, events);
  }

  @Test
  void runAttempt_thirdStillUnknown_stopsWithoutFourthAttemptOrRefundOrCommission() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    UnknownPaymentRetryCommand command = mock(UnknownPaymentRetryCommand.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    PaymentRecord thirdAttempt = payment(PaymentState.UNKNOWN, 2);

    when(store.findByReference("PAY-400")).thenReturn(Optional.of(thirdAttempt));
    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(thirdAttempt));
    when(command.execute("PAY-400", "ELECTROCO"))
        .thenReturn(new CommandResult(Outcome.STILL_UNKNOWN, null, "PENDING", "still unknown"));

    UnknownPaymentRetryService service =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            events,
            UNKNOWN_AT.plus(Duration.ofMinutes(15)));

    assertEquals(Optional.of(Outcome.STILL_UNKNOWN), service.runAttempt("PAY-400", 3));
    verify(scheduler, never()).schedule(anyString(), eq(4), any(Instant.class), any());
    verifyNoInteractions(settlement, events);
    verify(store, never()).updatePaymentState(any(), any(), any(), any(), any());
    verify(store, never()).insertRefundTransaction(any(), any());
  }

  @Test
  void runAttempt_confirmed_settlesAndPublishesIsolatedEventsAfterCommit() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    UnknownPaymentRetryCommand command = mock(UnknownPaymentRetryCommand.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    AtomicBoolean committed = new AtomicBoolean(false);
    AtomicBoolean publishedBeforeCommit = new AtomicBoolean(false);
    PaymentRecord payment = payment(PaymentState.UNKNOWN, 0);
    Instant now = UNKNOWN_AT.plus(Duration.ofMinutes(1));

    when(store.findByReference("PAY-400")).thenReturn(Optional.of(payment));
    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(payment));
    when(command.execute("PAY-400", "ELECTROCO"))
        .thenReturn(new CommandResult(Outcome.CONFIRMED, "BR-OK", null, null));
    doAnswer(
            inv -> {
              if (!committed.get()) {
                publishedBeforeCommit.set(true);
              }
              throw new RuntimeException("simulated listener failure");
            })
        .when(events)
        .publishEvent(any(PaymentCompletedEvent.class));

    UnknownPaymentRetryService service =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(new AtomicBoolean(), committed),
            events,
            now);

    assertEquals(Optional.of(Outcome.CONFIRMED), service.runAttempt("PAY-400", 1));
    assertFalse(publishedBeforeCommit.get());
    verify(settlement)
        .settleCompleted(
            payment,
            PaymentSettlementPort.RETRY_ACTOR_ID,
            PaymentSettlementPort.RETRY_ACTOR_COMPONENT);
    verify(store)
        .updatePaymentState(payment.transactionId(), PaymentState.COMPLETED, "BR-OK", null, now);
    verify(store).updateTransactionStatus(payment.transactionId(), "COMPLETED");
    verify(store)
        .recordTransition(
            eq(payment.transactionId()),
            eq(PaymentState.UNKNOWN),
            eq(PaymentState.COMPLETED),
            eq(JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER),
            anyString(),
            eq(now));
    verify(events).publishEvent(any(PaymentCompletedEvent.class));
    verify(events).publishEvent(any(PaymentResolvedEvent.class));
  }

  @Test
  void runAttempt_refused_insertsRefundTransactionAndRefundAndPublishesEventsAfterCommit() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    UnknownPaymentRetryCommand command = mock(UnknownPaymentRetryCommand.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    PaymentRecord payment = payment(PaymentState.UNKNOWN, 0);
    UUID refundTxId = UUID.randomUUID();
    Instant now = UNKNOWN_AT.plus(Duration.ofMinutes(1));

    when(store.findByReference("PAY-400")).thenReturn(Optional.of(payment));
    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(payment));
    when(store.refundExists(payment.transactionId())).thenReturn(false);
    when(store.insertRefundTransaction(payment, now)).thenReturn(refundTxId);
    when(command.execute("PAY-400", "ELECTROCO"))
        .thenReturn(new CommandResult(Outcome.REFUSED, null, "DECLINED", "rejected by biller"));
    doThrow(new RuntimeException("listener failure"))
        .when(events)
        .publishEvent(any(PaymentFailedEvent.class));

    UnknownPaymentRetryService service =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            events,
            now);

    assertEquals(Optional.of(Outcome.REFUSED), service.runAttempt("PAY-400", 1));
    verify(settlement)
        .settleRefused(
            eq(payment),
            eq("DECLINED"),
            anyString(),
            eq(PaymentSettlementPort.RETRY_ACTOR_ID),
            eq(PaymentSettlementPort.RETRY_ACTOR_COMPONENT));

    InOrder order = inOrder(store);
    order
        .verify(store)
        .updatePaymentState(
            eq(payment.transactionId()), eq(PaymentState.FAILED), any(), any(), eq(now));
    order
        .verify(store)
        .recordTransition(
            eq(payment.transactionId()),
            eq(PaymentState.UNKNOWN),
            eq(PaymentState.FAILED),
            eq(JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER),
            anyString(),
            eq(now));
    order.verify(store).refundExists(payment.transactionId());
    order.verify(store).insertRefundTransaction(payment, now);
    order
        .verify(store)
        .insertRefund(eq(refundTxId), eq(payment.transactionId()), anyString(), eq(now));
    order
        .verify(store)
        .updatePaymentState(
            eq(payment.transactionId()), eq(PaymentState.REFUNDED), any(), any(), eq(now));
    order.verify(store).updateTransactionStatus(payment.transactionId(), "REFUNDED");
    order
        .verify(store)
        .recordTransition(
            eq(payment.transactionId()),
            eq(PaymentState.FAILED),
            eq(PaymentState.REFUNDED),
            eq(JdbcPaymentRetryStore.TRIGGER_RETRY_SCHEDULER),
            anyString(),
            eq(now));

    verify(events).publishEvent(any(PaymentFailedEvent.class));
    verify(events).publishEvent(any(PaymentResolvedEvent.class));
  }

  @Test
  void onPaymentResolved_cancelsScheduledRetry() {
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    UnknownPaymentRetryService service =
        service(
            mock(PaymentRetryStore.class),
            mock(UnknownPaymentRetryCommand.class),
            mock(PaymentSettlementPort.class),
            scheduler,
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            mock(ApplicationEventPublisher.class),
            UNKNOWN_AT);

    service.onPaymentResolved(
        new PaymentResolvedEvent("PAY-400", UUID.randomUUID(), PaymentState.COMPLETED, UNKNOWN_AT));

    verify(scheduler).cancel("PAY-400");
  }

  @Test
  void runAttempt_skipsWhenPaymentNoLongerUnknownOrAttemptIsStale() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    UnknownPaymentRetryCommand command = mock(UnknownPaymentRetryCommand.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

    when(store.findByReference("PAY-400"))
        .thenReturn(Optional.of(payment(PaymentState.COMPLETED, 0)));

    UnknownPaymentRetryService service =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            events,
            UNKNOWN_AT);

    assertTrue(service.runAttempt("PAY-400", 1).isEmpty());
    verifyNoInteractions(command, settlement, scheduler, events);

    when(store.findByReference("PAY-400"))
        .thenReturn(Optional.of(payment(PaymentState.UNKNOWN, 1)));
    assertTrue(service.runAttempt("PAY-400", 1).isEmpty());
    verifyNoInteractions(command, settlement, scheduler, events);
  }

  @Test
  void confirmFromSettlement_unknownPayment_settlesOnceAndPublishesEventsAfterCommit() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    UnknownPaymentRetryCommand command = mock(UnknownPaymentRetryCommand.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    AtomicBoolean committed = new AtomicBoolean(false);
    AtomicBoolean publishedBeforeCommit = new AtomicBoolean(false);
    PaymentRecord payment = payment(PaymentState.UNKNOWN, 0);
    Instant now = UNKNOWN_AT.plus(Duration.ofMinutes(2));

    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(payment));
    doAnswer(
            inv -> {
              if (!committed.get()) {
                publishedBeforeCommit.set(true);
              }
              return null;
            })
        .when(events)
        .publishEvent(any(Object.class));

    UnknownPaymentRetryService service =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(new AtomicBoolean(), committed),
            events,
            now);

    assertTrue(service.confirmFromSettlement("  PAY-400  ", "  BR-SETTLE  "));
    assertFalse(publishedBeforeCommit.get());
    verify(settlement).settleCompleted(payment, "SYSTEM", "RECONCILIATION");
    verify(store)
        .updatePaymentState(
            payment.transactionId(), PaymentState.COMPLETED, "BR-SETTLE", null, now);
    verify(store).updateTransactionStatus(payment.transactionId(), "COMPLETED");
    verify(store)
        .recordTransition(
            eq(payment.transactionId()),
            eq(PaymentState.UNKNOWN),
            eq(PaymentState.COMPLETED),
            eq(JdbcPaymentRetryStore.TRIGGER_RECONCILIATION),
            eq("Settlement file confirmed payment"),
            eq(now));

    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(events, times(2)).publishEvent(eventCaptor.capture());
    PaymentCompletedEvent completed = (PaymentCompletedEvent) eventCaptor.getAllValues().get(0);
    assertEquals("PAY-400", completed.paymentReference());
    assertEquals("BR-SETTLE", completed.billerReference());
    PaymentResolvedEvent resolved = (PaymentResolvedEvent) eventCaptor.getAllValues().get(1);
    assertEquals(PaymentState.COMPLETED, resolved.finalState());
    verifyNoInteractions(command, scheduler);
  }

  @Test
  void confirmFromSettlement_duplicateOrOtherState_isNoOp() {
    for (PaymentState state :
        List.of(
            PaymentState.COMPLETED,
            PaymentState.FAILED,
            PaymentState.REFUNDED,
            PaymentState.SENT_TO_BILLER)) {
      PaymentRetryStore store = mock(PaymentRetryStore.class);
      PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
      ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
      PaymentRecord payment = payment(state, 0);
      when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(payment));

      UnknownPaymentRetryService service =
          service(
              store,
              mock(UnknownPaymentRetryCommand.class),
              settlement,
              mock(RetrySchedulerPort.class),
              fakeTx(new AtomicBoolean(), new AtomicBoolean()),
              events,
              UNKNOWN_AT.plus(Duration.ofMinutes(2)));

      assertFalse(service.confirmFromSettlement("PAY-400", "BR-SETTLE"));
      verifyNoInteractions(settlement, events);
      verify(store, never()).updatePaymentState(any(), any(), any(), any(), any());
      verify(store, never()).insertRefundTransaction(any(), any());
    }
  }

  @Test
  void confirmAndFailFromSettlement_blankReferenceOrMissingPayment_isNoOp() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    UnknownPaymentRetryService service =
        service(
            store,
            mock(UnknownPaymentRetryCommand.class),
            settlement,
            mock(RetrySchedulerPort.class),
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            events,
            UNKNOWN_AT);

    assertFalse(service.confirmFromSettlement(null, "BR"));
    assertFalse(service.confirmFromSettlement("   ", "BR"));
    assertFalse(service.failFromSettlement(null, "reason"));
    assertFalse(service.failFromSettlement("   ", "reason"));
    verifyNoInteractions(store, settlement, events);

    when(store.findByReferenceForUpdate("PAY-MISSING")).thenReturn(Optional.empty());
    assertFalse(service.confirmFromSettlement("PAY-MISSING", "BR"));
    assertFalse(service.failFromSettlement("PAY-MISSING", "reason"));
    verifyNoInteractions(settlement, events);
  }

  @Test
  void failFromSettlement_unknownPayment_releasesAndRefundsOnceAfterCommit() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    UnknownPaymentRetryCommand command = mock(UnknownPaymentRetryCommand.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    RetrySchedulerPort scheduler = mock(RetrySchedulerPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    AtomicBoolean committed = new AtomicBoolean(false);
    AtomicBoolean publishedBeforeCommit = new AtomicBoolean(false);
    PaymentRecord payment = payment(PaymentState.UNKNOWN, 0);
    UUID refundTxId = UUID.randomUUID();
    Instant now = UNKNOWN_AT.plus(Duration.ofMinutes(2));
    String reason = "Marked FAILED in settlement file for 2026-12-17";

    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(payment));
    when(store.refundExists(payment.transactionId())).thenReturn(false);
    when(store.insertRefundTransaction(payment, now)).thenReturn(refundTxId);
    doAnswer(
            inv -> {
              if (!committed.get()) {
                publishedBeforeCommit.set(true);
              }
              return null;
            })
        .when(events)
        .publishEvent(any(Object.class));

    UnknownPaymentRetryService service =
        service(
            store,
            command,
            settlement,
            scheduler,
            fakeTx(new AtomicBoolean(), committed),
            events,
            now);

    assertTrue(service.failFromSettlement(" PAY-400 ", reason));
    assertFalse(publishedBeforeCommit.get());
    verify(settlement)
        .settleRefused(payment, "SETTLEMENT_FAILED", reason, "SYSTEM", "RECONCILIATION");

    InOrder order = inOrder(store);
    order
        .verify(store)
        .updatePaymentState(
            eq(payment.transactionId()), eq(PaymentState.FAILED), eq(null), eq(reason), eq(now));
    order
        .verify(store)
        .recordTransition(
            eq(payment.transactionId()),
            eq(PaymentState.UNKNOWN),
            eq(PaymentState.FAILED),
            eq(JdbcPaymentRetryStore.TRIGGER_RECONCILIATION),
            eq(reason),
            eq(now));
    order.verify(store).refundExists(payment.transactionId());
    order.verify(store).insertRefundTransaction(payment, now);
    order.verify(store).insertRefund(refundTxId, payment.transactionId(), reason, now);
    order
        .verify(store)
        .updatePaymentState(
            eq(payment.transactionId()), eq(PaymentState.REFUNDED), eq(null), eq(reason), eq(now));
    order.verify(store).updateTransactionStatus(payment.transactionId(), "REFUNDED");
    order
        .verify(store)
        .recordTransition(
            eq(payment.transactionId()),
            eq(PaymentState.FAILED),
            eq(PaymentState.REFUNDED),
            eq(JdbcPaymentRetryStore.TRIGGER_RECONCILIATION),
            eq("Settlement failed: hold released and refunded"),
            eq(now));

    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(events, times(2)).publishEvent(eventCaptor.capture());
    PaymentFailedEvent failed = (PaymentFailedEvent) eventCaptor.getAllValues().get(0);
    assertEquals("PAY-400", failed.paymentReference());
    assertEquals(reason, failed.failureReason());
    PaymentResolvedEvent resolved = (PaymentResolvedEvent) eventCaptor.getAllValues().get(1);
    assertEquals(PaymentState.REFUNDED, resolved.finalState());
    verifyNoInteractions(command, scheduler);
  }

  @Test
  void failFromSettlement_whenRefundExists_skipsDuplicateRefundButResolvesState() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    PaymentRecord payment = payment(PaymentState.UNKNOWN, 0);
    Instant now = UNKNOWN_AT.plus(Duration.ofMinutes(2));
    String reason = "Missing from settlement file for 2026-12-17";

    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(payment));
    when(store.refundExists(payment.transactionId())).thenReturn(true);

    UnknownPaymentRetryService service =
        service(
            store,
            mock(UnknownPaymentRetryCommand.class),
            settlement,
            mock(RetrySchedulerPort.class),
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            events,
            now);

    assertTrue(service.failFromSettlement("PAY-400", reason));
    verify(settlement)
        .settleRefused(payment, "SETTLEMENT_FAILED", reason, "SYSTEM", "RECONCILIATION");
    verify(store, never()).insertRefundTransaction(any(), any());
    verify(store, never()).insertRefund(any(), any(), any(), any());
    verify(store)
        .updatePaymentState(
            eq(payment.transactionId()), eq(PaymentState.REFUNDED), eq(null), eq(reason), eq(now));
    verify(events).publishEvent(any(PaymentFailedEvent.class));
    verify(events).publishEvent(any(PaymentResolvedEvent.class));
  }

  @Test
  void failFromSettlement_duplicateOrOtherState_isNoOp() {
    for (PaymentState state :
        List.of(PaymentState.REFUNDED, PaymentState.FAILED, PaymentState.COMPLETED)) {
      PaymentRetryStore store = mock(PaymentRetryStore.class);
      PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
      ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
      PaymentRecord payment = payment(state, 0);
      when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(payment));

      UnknownPaymentRetryService service =
          service(
              store,
              mock(UnknownPaymentRetryCommand.class),
              settlement,
              mock(RetrySchedulerPort.class),
              fakeTx(new AtomicBoolean(), new AtomicBoolean()),
              events,
              UNKNOWN_AT.plus(Duration.ofMinutes(2)));

      assertFalse(service.failFromSettlement("PAY-400", "reason"));
      verifyNoInteractions(settlement, events);
      verify(store, never()).refundExists(any());
      verify(store, never()).insertRefundTransaction(any(), any());
    }
  }

  @Test
  void failFromSettlement_blankReason_usesFallbackReason() {
    PaymentRetryStore store = mock(PaymentRetryStore.class);
    PaymentSettlementPort settlement = mock(PaymentSettlementPort.class);
    PaymentRecord payment = payment(PaymentState.UNKNOWN, 0);
    Instant now = UNKNOWN_AT.plus(Duration.ofMinutes(2));

    when(store.findByReferenceForUpdate("PAY-400")).thenReturn(Optional.of(payment));
    when(store.refundExists(payment.transactionId())).thenReturn(true);

    UnknownPaymentRetryService service =
        service(
            store,
            mock(UnknownPaymentRetryCommand.class),
            settlement,
            mock(RetrySchedulerPort.class),
            fakeTx(new AtomicBoolean(), new AtomicBoolean()),
            mock(ApplicationEventPublisher.class),
            now);

    assertTrue(service.failFromSettlement("PAY-400", "   "));
    verify(settlement)
        .settleRefused(
            payment,
            "SETTLEMENT_FAILED",
            "Settlement marked payment as failed",
            "SYSTEM",
            "RECONCILIATION");
  }

  private static UnknownPaymentRetryService service(
      PaymentRetryStore store,
      UnknownPaymentRetryCommand command,
      PaymentSettlementPort settlement,
      RetrySchedulerPort scheduler,
      TransactionOperations tx,
      ApplicationEventPublisher events,
      Instant now) {
    return new UnknownPaymentRetryService(
        store, command, settlement, scheduler, tx, events, Clock.fixed(now, ZoneOffset.UTC));
  }

  private static PaymentRecord payment(PaymentState state, int completedAttempts) {
    return new PaymentRecord(
        UUID.randomUUID(),
        UUID.randomUUID(),
        "POS_TERMINAL",
        "ELECTROCO",
        "PAY-400",
        "01012345678",
        null,
        new BigDecimal("100.00"),
        new BigDecimal("10.00"),
        new BigDecimal("110.00"),
        state,
        UNKNOWN_AT,
        completedAttempts);
  }

  private static TransactionOperations fakeTx(AtomicBoolean inTx, AtomicBoolean committedFlag) {
    return new TransactionOperations() {
      @Override
      public <T> T execute(TransactionCallback<T> action) {
        TransactionSynchronizationManager.initSynchronization();
        inTx.set(true);
        try {
          T result = action.doInTransaction(new SimpleTransactionStatus());
          inTx.set(false);
          committedFlag.set(true);
          List<TransactionSynchronization> syncs =
              List.copyOf(TransactionSynchronizationManager.getSynchronizations());
          syncs.forEach(TransactionSynchronization::afterCommit);
          syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
          return result;
        } finally {
          inTx.set(false);
          TransactionSynchronizationManager.clearSynchronization();
        }
      }
    };
  }
}
