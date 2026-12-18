package com.DelayedPay.DelayedPay.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.accounts.domain.PaymentHold;
import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionStatus;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionType;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalance;
import com.DelayedPay.DelayedPay.accounts.repository.TransactionRepository;
import com.DelayedPay.DelayedPay.accounts.service.AccountLockGuard;
import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.auth.Role;
import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.fees.domain.FeeService;
import com.DelayedPay.DelayedPay.fraud.domain.FraudCheckChain;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.repository.JdbcBillPaymentSubmissionStore;
import com.DelayedPay.DelayedPay.payment.repository.JdbcBillPaymentSubmissionStore.BillPaymentResult;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.payment.retry.service.BillerCallTimeoutGuard;
import com.DelayedPay.DelayedPay.payment.retry.service.PaymentTimeoutHandler;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService.SubmitPaymentCommand;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentFailedEvent;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionOperations;

class BillPaymentSubmissionServiceTest {

  private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID ACCOUNT_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
  private static final UUID TRANSACTION_ID =
      UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
  private static final UUID BILLER_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
  private static final UUID REFUND_ID = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");
  private static final String BILLER_CODE = "ELECTROCO";
  private static final String CUSTOMER_PHONE = "01012345678";
  private static final String PAYMENT_REFERENCE = "PAY-1234-5678";
  private static final BigDecimal PRINCIPAL = new BigDecimal("100.00");
  private static final BigDecimal FEE = new BigDecimal("2.50");
  private static final BigDecimal TOTAL = new BigDecimal("102.50");
  private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void submitsAndCompletesPayment() {
    Fixture fixture = new Fixture();
    when(fixture.adapter.submit(any(BillerPaymentRequest.class)))
        .thenReturn(new BillerPaymentResponse("COMPLETED", "BILLER-REF", null, null));
    when(fixture.paymentRetryStore.findByReferenceForUpdate(anyString()))
        .thenReturn(Optional.of(paymentRecord(PaymentState.SENT_TO_BILLER)));

    var result =
        fixture.service.submit(
            USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, command("key-1"));

    assertEquals(PaymentState.COMPLETED, result.state());
    assertFalse(result.idempotentReplay());
    verify(fixture.walletOperations)
        .holdFunds(eq(ACCOUNT_ID), any(UUID.class), eq(TOTAL), eq(USER_ID.toString()), anyString());
    verify(fixture.paymentSettlementPort).settleCompleted(any(PaymentRecord.class));
    verify(fixture.eventPublisher).publishEvent(any(PaymentCompletedEvent.class));
    verify(fixture.adapter).submit(any(BillerPaymentRequest.class));
  }

  @Test
  void duplicateIdempotencyKeyReturnsReplayWithoutSecondHoldOrSubmit() {
    Fixture fixture = new Fixture();
    Transaction existing =
        new Transaction(
            TRANSACTION_ID,
            ACCOUNT_ID,
            TransactionType.BILL_PAYMENT,
            "key-1",
            PRINCIPAL,
            FEE,
            TOTAL,
            TransactionStatus.COMPLETED,
            NOW);
    when(fixture.transactionRepository.findByAccountIdAndIdempotencyKey(ACCOUNT_ID, "key-1"))
        .thenReturn(Optional.empty(), Optional.of(existing));
    when(fixture.billPaymentStore.findByTransactionId(TRANSACTION_ID))
        .thenReturn(
            Optional.of(new BillPaymentResult(PAYMENT_REFERENCE, "COMPLETED", "BILLER-REF", null)));
    when(fixture.adapter.submit(any(BillerPaymentRequest.class)))
        .thenReturn(new BillerPaymentResponse("COMPLETED", "BILLER-REF", null, null));
    when(fixture.paymentRetryStore.findByReferenceForUpdate(anyString()))
        .thenReturn(Optional.of(paymentRecord(PaymentState.SENT_TO_BILLER)));

    var first =
        fixture.service.submit(
            USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, command("key-1"));
    var second =
        fixture.service.submit(
            USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, command("key-1"));

    assertEquals(PaymentState.COMPLETED, first.state());
    assertTrue(second.idempotentReplay());
    assertEquals(PaymentState.COMPLETED, second.state());
    verify(fixture.walletOperations, times(1))
        .holdFunds(eq(ACCOUNT_ID), any(UUID.class), eq(TOTAL), eq(USER_ID.toString()), anyString());
    verify(fixture.adapter, times(1)).submit(any(BillerPaymentRequest.class));
  }

  @Test
  void timeoutRoutesToPaymentTimeoutHandlerWithoutRelease() {
    Fixture fixture = new Fixture();
    when(fixture.adapter.submit(any(BillerPaymentRequest.class)))
        .thenReturn(new BillerPaymentResponse("UNKNOWN", null, "BILLER_TIMEOUT", "timed out"));
    when(fixture.paymentTimeoutHandler.handleTimeout(anyString(), eq("timed out")))
        .thenReturn(true);
    when(fixture.paymentRetryStore.findByReference(anyString()))
        .thenReturn(Optional.of(paymentRecord(PaymentState.UNKNOWN)));

    var result =
        fixture.service.submit(
            USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, command("key-1"));

    assertEquals(PaymentState.UNKNOWN, result.state());
    verify(fixture.paymentTimeoutHandler).handleTimeout(anyString(), eq("timed out"));
    verify(fixture.paymentSettlementPort, never()).settleCompleted(any(PaymentRecord.class));
    verify(fixture.paymentSettlementPort, never())
        .settleRefused(any(PaymentRecord.class), anyString(), anyString());
  }

  @Test
  void unexpectedAdapterRuntimeExceptionRoutesToTimeoutHandler() {
    Fixture fixture = new Fixture();
    when(fixture.billerCallTimeoutGuard.execute(anyString(), any()))
        .thenThrow(new IllegalStateException("boom"));
    when(fixture.paymentTimeoutHandler.handleTimeout(anyString(), eq("boom"))).thenReturn(true);
    when(fixture.paymentRetryStore.findByReference(anyString()))
        .thenReturn(Optional.of(paymentRecord(PaymentState.UNKNOWN)));

    var result =
        fixture.service.submit(
            USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, command("key-1"));

    assertEquals(PaymentState.UNKNOWN, result.state());
    verify(fixture.paymentTimeoutHandler).handleTimeout(anyString(), eq("boom"));
    verify(fixture.paymentSettlementPort, never())
        .settleRefused(any(PaymentRecord.class), anyString(), anyString());
  }

  @Test
  void fraudRejectionMarksPaymentRejectedWithoutHoldOrBillerCall() {
    Fixture fixture = new Fixture();
    when(fixture.fraudCheckChain.runChecks(any(PaymentCheckContext.class)))
        .thenReturn(Optional.of(RejectReason.ACCOUNT_BLOCKED));

    var result =
        fixture.service.submit(
            USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, command("key-1"));

    assertEquals(PaymentState.REJECTED, result.state());
    verify(fixture.walletOperations, never())
        .holdFunds(
            any(UUID.class), any(UUID.class), any(BigDecimal.class), anyString(), anyString());
    verify(fixture.adapter, never()).submit(any(BillerPaymentRequest.class));
    verify(fixture.auditLogger)
        .record(
            eq(USER_ID.toString()),
            anyString(),
            eq("BILL_PAYMENT"),
            anyString(),
            eq("ACCOUNT_BLOCKED"),
            anyString());
  }

  @Test
  void billerRefusalReleasesHoldAndTransitionsFailedThenRefunded() {
    Fixture fixture = new Fixture();
    when(fixture.adapter.submit(any(BillerPaymentRequest.class)))
        .thenReturn(new BillerPaymentResponse("FAILED", null, "BILL_REJECTED", "rejected"));
    when(fixture.paymentRetryStore.findByReferenceForUpdate(anyString()))
        .thenReturn(Optional.of(paymentRecord(PaymentState.SENT_TO_BILLER)));
    when(fixture.paymentRetryStore.refundExists(TRANSACTION_ID)).thenReturn(false);
    when(fixture.paymentRetryStore.insertRefundTransaction(any(PaymentRecord.class), any()))
        .thenReturn(REFUND_ID);

    var result =
        fixture.service.submit(
            USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, command("key-1"));

    assertEquals(PaymentState.REFUNDED, result.state());
    verify(fixture.paymentSettlementPort)
        .settleRefused(any(PaymentRecord.class), eq("BILL_REJECTED"), eq("rejected"));
    verify(fixture.paymentRetryStore)
        .updatePaymentState(
            eq(TRANSACTION_ID), eq(PaymentState.FAILED), any(), eq("rejected"), any());
    verify(fixture.paymentRetryStore)
        .updatePaymentState(
            eq(TRANSACTION_ID), eq(PaymentState.REFUNDED), any(), eq("rejected"), any());
    verify(fixture.paymentRetryStore).insertRefundTransaction(any(PaymentRecord.class), any());
    verify(fixture.paymentRetryStore)
        .insertRefund(eq(REFUND_ID), eq(TRANSACTION_ID), eq("rejected"), any());
    verify(fixture.eventPublisher).publishEvent(any(PaymentFailedEvent.class));
  }

  @Test
  void rejectsInvalidAmountBeforeAnySideEffect() {
    Fixture fixture = new Fixture();
    SubmitPaymentCommand invalid =
        new SubmitPaymentCommand(BILLER_CODE, "METER-1", new BigDecimal("10.001"), null, "key-1");

    assertThrows(
        IllegalArgumentException.class,
        () -> fixture.service.submit(USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, invalid));

    verifyNoInteractions(
        fixture.transactionRepository, fixture.walletOperations, fixture.billPaymentStore);
  }

  @Test
  void normalizesBillerCodeBeforeLookupsAndBillerCall() {
    Fixture fixture = new Fixture();
    when(fixture.adapter.submit(any(BillerPaymentRequest.class)))
        .thenReturn(new BillerPaymentResponse("COMPLETED", "BILLER-REF", null, null));
    when(fixture.paymentRetryStore.findByReferenceForUpdate(anyString()))
        .thenReturn(Optional.of(paymentRecord(PaymentState.SENT_TO_BILLER)));
    SubmitPaymentCommand unnormalized =
        new SubmitPaymentCommand("  electroco ", "METER-1", PRINCIPAL, null, "key-1");

    var result =
        fixture.service.submit(USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, unnormalized);

    assertEquals(PaymentState.COMPLETED, result.state());
    verify(fixture.billPaymentStore).findActiveBillerId(BILLER_CODE);
    verify(fixture.feeService)
        .calculateFee(eq(BILLER_CODE), any(BigDecimal.class), any(LocalDate.class));
    verify(fixture.adapter).submit(argThat(request -> BILLER_CODE.equals(request.billerCode())));
  }

  @Test
  void replayReturnsStoredResultBeforeNewPaymentPrerequisites() {
    Fixture fixture = new Fixture();
    Transaction existing =
        new Transaction(
            TRANSACTION_ID,
            ACCOUNT_ID,
            TransactionType.BILL_PAYMENT,
            "key-1",
            PRINCIPAL,
            FEE,
            TOTAL,
            TransactionStatus.COMPLETED,
            NOW);
    when(fixture.transactionRepository.findByAccountIdAndIdempotencyKey(ACCOUNT_ID, "key-1"))
        .thenReturn(Optional.of(existing));
    when(fixture.billPaymentStore.findByTransactionId(TRANSACTION_ID))
        .thenReturn(
            Optional.of(new BillPaymentResult(PAYMENT_REFERENCE, "COMPLETED", "BILLER-REF", null)));

    var result =
        fixture.service.submit(
            USER_ID, ACCOUNT_ID, Role.CUSTOMER, CUSTOMER_PHONE, command("key-1"));

    assertTrue(result.idempotentReplay());
    assertEquals(PaymentState.COMPLETED, result.state());
    assertEquals(PAYMENT_REFERENCE, result.paymentReference());
    verify(fixture.billPaymentStore, never()).findActiveBillerId(anyString());
    verify(fixture.billPaymentStore, never()).paymentReferenceExists(anyString());
    verifyNoInteractions(fixture.billerAdapterFactory, fixture.feeService);
    verify(fixture.adapter, never()).submit(any(BillerPaymentRequest.class));
  }

  @Test
  void agentPaymentRejectsInactiveOrForeignTerminalBeforeAnySideEffect() {
    Fixture fixture = new Fixture();
    when(fixture.billPaymentStore.isActiveAgentTerminal(USER_ID, ACCOUNT_ID)).thenReturn(false);
    SubmitPaymentCommand agentCommand =
        new SubmitPaymentCommand(BILLER_CODE, "METER-1", PRINCIPAL, CUSTOMER_PHONE, "key-1");

    assertThrows(
        UnauthorizedOperationException.class,
        () ->
            fixture.service.submit(USER_ID, ACCOUNT_ID, Role.AGENT, "AGT-CAIRO-01", agentCommand));

    verify(fixture.billPaymentStore).isActiveAgentTerminal(USER_ID, ACCOUNT_ID);
    verify(fixture.transactionRepository, never()).saveAndFlush(any(Transaction.class));
    verifyNoInteractions(
        fixture.walletOperations, fixture.feeService, fixture.billerAdapterFactory);
    verify(fixture.adapter, never()).submit(any(BillerPaymentRequest.class));
  }

  private static SubmitPaymentCommand command(String idempotencyKey) {
    return new SubmitPaymentCommand(BILLER_CODE, "METER-1", PRINCIPAL, null, idempotencyKey);
  }

  private static PaymentRecord paymentRecord(PaymentState state) {
    return new PaymentRecord(
        TRANSACTION_ID,
        ACCOUNT_ID,
        "WALLET",
        BILLER_CODE,
        PAYMENT_REFERENCE,
        CUSTOMER_PHONE,
        null,
        PRINCIPAL,
        FEE,
        TOTAL,
        state,
        NOW,
        0);
  }

  private static final class Fixture {

    private final TransactionRepository transactionRepository = mock(TransactionRepository.class);
    private final JdbcBillPaymentSubmissionStore billPaymentStore =
        mock(JdbcBillPaymentSubmissionStore.class);
    private final WalletOperations walletOperations = mock(WalletOperations.class);
    private final AccountLockGuard accountLockGuard = mock(AccountLockGuard.class);
    private final FeeService feeService = mock(FeeService.class);
    private final FraudCheckChain fraudCheckChain = mock(FraudCheckChain.class);
    private final BillerAdapterFactory billerAdapterFactory = mock(BillerAdapterFactory.class);
    private final BillerCallTimeoutGuard billerCallTimeoutGuard =
        mock(BillerCallTimeoutGuard.class);
    private final PaymentRetryStore paymentRetryStore = mock(PaymentRetryStore.class);
    private final PaymentSettlementPort paymentSettlementPort = mock(PaymentSettlementPort.class);
    private final PaymentTimeoutHandler paymentTimeoutHandler = mock(PaymentTimeoutHandler.class);
    private final AuditLogger auditLogger = mock(AuditLogger.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final BillerAdapter adapter = mock(BillerAdapter.class);
    private final BillPaymentSubmissionService service;

    private Fixture() {
      when(billerAdapterFactory.getAdapter(BILLER_CODE)).thenReturn(adapter);
      when(billPaymentStore.findActiveBillerId(BILLER_CODE)).thenReturn(BILLER_ID);
      when(billPaymentStore.paymentReferenceExists(anyString())).thenReturn(false);
      when(feeService.calculateFee(eq(BILLER_CODE), any(BigDecimal.class), any(LocalDate.class)))
          .thenReturn(FEE);
      when(fraudCheckChain.runChecks(any(PaymentCheckContext.class))).thenReturn(Optional.empty());
      when(walletOperations.getBalance(ACCOUNT_ID))
          .thenReturn(new WalletBalance(new BigDecimal("1000.00"), BigDecimal.ZERO));
      when(walletOperations.holdFunds(
              eq(ACCOUNT_ID), any(UUID.class), eq(TOTAL), anyString(), anyString()))
          .thenReturn(mock(PaymentHold.class));
      when(transactionRepository.findByAccountIdAndIdempotencyKey(eq(ACCOUNT_ID), anyString()))
          .thenReturn(Optional.empty());
      when(transactionRepository.saveAndFlush(any(Transaction.class)))
          .thenAnswer(invocation -> invocation.getArgument(0));
      when(billerCallTimeoutGuard.execute(eq(BILLER_CODE), any()))
          .thenAnswer(invocation -> {
            Supplier<BillerPaymentResponse> supplier = invocation.getArgument(1);
            return supplier.get();
          });

      service =
          new BillPaymentSubmissionService(
              transactionRepository,
              billPaymentStore,
              walletOperations,
              accountLockGuard,
              feeService,
              fraudCheckChain,
              billerAdapterFactory,
              billerCallTimeoutGuard,
              paymentRetryStore,
              paymentSettlementPort,
              paymentTimeoutHandler,
              auditLogger,
              eventPublisher,
              TransactionOperations.withoutTransaction(),
              CLOCK);
    }
  }
}
