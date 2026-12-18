package com.DelayedPay.DelayedPay.payment.service;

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
import com.DelayedPay.DelayedPay.payment.domain.state.PaymentStateMachine;
import com.DelayedPay.DelayedPay.payment.repository.JdbcBillPaymentSubmissionStore;
import com.DelayedPay.DelayedPay.payment.repository.JdbcBillPaymentSubmissionStore.BillPaymentResult;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore.PaymentRecord;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.payment.retry.service.BillerCallTimeoutGuard;
import com.DelayedPay.DelayedPay.payment.retry.service.PaymentTimeoutHandler;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import com.DelayedPay.DelayedPay.shared.events.PaymentCompletedEvent;
import com.DelayedPay.DelayedPay.shared.events.PaymentFailedEvent;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public class BillPaymentSubmissionService {

  public record SubmitPaymentCommand(
      String billerCode,
      String billRef,
      BigDecimal amount,
      String customerPhone,
      String idempotencyKey) {}

  public record SubmitPaymentResult(
      String paymentReference,
      PaymentState state,
      String billerReference,
      String failureReason,
      boolean idempotentReplay) {}

  private static final Logger log = LoggerFactory.getLogger(BillPaymentSubmissionService.class);
  private static final String TRIGGER_SUBMISSION = "PAYMENT_SUBMISSION";
  private static final String ACTOR_COMPONENT = "BillPaymentSubmissionService";
  private static final String PHONE_PATTERN = "\\d{11}";

  private final TransactionRepository transactionRepository;
  private final JdbcBillPaymentSubmissionStore billPaymentStore;
  private final WalletOperations walletOperations;
  private final AccountLockGuard accountLockGuard;
  private final FeeService feeService;
  private final FraudCheckChain fraudCheckChain;
  private final BillerAdapterFactory billerAdapterFactory;
  private final BillerCallTimeoutGuard billerCallTimeoutGuard;
  private final PaymentRetryStore paymentRetryStore;
  private final PaymentSettlementPort paymentSettlementPort;
  private final PaymentTimeoutHandler paymentTimeoutHandler;
  private final AuditLogger auditLogger;
  private final ApplicationEventPublisher eventPublisher;
  private final TransactionOperations transactionOperations;
  private final Clock clock;

  public BillPaymentSubmissionService(
      TransactionRepository transactionRepository,
      JdbcBillPaymentSubmissionStore billPaymentStore,
      WalletOperations walletOperations,
      AccountLockGuard accountLockGuard,
      FeeService feeService,
      FraudCheckChain fraudCheckChain,
      BillerAdapterFactory billerAdapterFactory,
      BillerCallTimeoutGuard billerCallTimeoutGuard,
      PaymentRetryStore paymentRetryStore,
      PaymentSettlementPort paymentSettlementPort,
      PaymentTimeoutHandler paymentTimeoutHandler,
      AuditLogger auditLogger,
      ApplicationEventPublisher eventPublisher,
      TransactionOperations transactionOperations,
      Clock clock) {
    this.transactionRepository = transactionRepository;
    this.billPaymentStore = billPaymentStore;
    this.walletOperations = walletOperations;
    this.accountLockGuard = accountLockGuard;
    this.feeService = feeService;
    this.fraudCheckChain = fraudCheckChain;
    this.billerAdapterFactory = billerAdapterFactory;
    this.billerCallTimeoutGuard = billerCallTimeoutGuard;
    this.paymentRetryStore = paymentRetryStore;
    this.paymentSettlementPort = paymentSettlementPort;
    this.paymentTimeoutHandler = paymentTimeoutHandler;
    this.auditLogger = auditLogger;
    this.eventPublisher = eventPublisher;
    this.transactionOperations = transactionOperations;
    this.clock = clock;
  }

  public SubmitPaymentResult submit(
      UUID userId,
      UUID accountId,
      Role role,
      String actorIdentifier,
      SubmitPaymentCommand command) {
    Objects.requireNonNull(userId, "userId must not be null");
    Objects.requireNonNull(accountId, "accountId must not be null");
    Objects.requireNonNull(role, "role must not be null");
    validate(command);

    String billerCode = normalizeBillerCode(command.billerCode());
    BigDecimal principal = normalizeAmount(command.amount());

    PreparedPayment prepared =
        transactionOperations.execute(status ->
            preparePayment(
                userId,
                accountId,
                role,
                userId.toString(),
                actorIdentifier,
                command,
                billerCode,
                principal));
    if (prepared == null) {
      throw new IllegalStateException("Could not prepare payment");
    }
    SubmitPaymentResult result = prepared.result();
    if (result.idempotentReplay() || result.state() != PaymentState.SENT_TO_BILLER) {
      return result;
    }

    String paymentReference = result.paymentReference();
    BillerPaymentResponse response;
    try {
      response =
          billerCallTimeoutGuard.execute(
              billerCode,
              () ->
                  prepared
                      .adapter()
                      .submit(
                          new BillerPaymentRequest(
                              paymentReference,
                              billerCode,
                              command.billRef(),
                              principal,
                              prepared.customerPhone())));
    } catch (RuntimeException ex) {
      log.error("Biller submit failed unexpectedly for payment {}", paymentReference, ex);
      paymentTimeoutHandler.handleTimeout(
          paymentReference, safeMessage(ex.getMessage(), "Biller submit failed"));
      return currentResult(paymentReference, false);
    }

    if (response != null && "COMPLETED".equalsIgnoreCase(response.status())) {
      SubmitPaymentResult completed =
          transactionOperations.execute(status -> completeIfSent(paymentReference, response));
      return completed != null ? completed : currentResult(paymentReference, false);
    }
    if (response != null && "FAILED".equalsIgnoreCase(response.status())) {
      SubmitPaymentResult refused =
          transactionOperations.execute(status -> refuseIfSent(paymentReference, response));
      return refused != null ? refused : currentResult(paymentReference, false);
    }
    if (response != null && "SENT_TO_BILLER".equalsIgnoreCase(response.status())) {
      return currentResult(paymentReference, false);
    }

    paymentTimeoutHandler.handleTimeout(paymentReference, timeoutReason(response));
    return currentResult(paymentReference, false);
  }

  private PreparedPayment preparePayment(
      UUID userId,
      UUID accountId,
      Role role,
      String actorId,
      String actorIdentifier,
      SubmitPaymentCommand command,
      String billerCode,
      BigDecimal principal) {
    accountLockGuard.lockAccount(accountId);

    Optional<Transaction> existing =
        transactionRepository.findByAccountIdAndIdempotencyKey(accountId, command.idempotencyKey());
    if (existing.isPresent()) {
      return new PreparedPayment(replay(existing.get()), null, null);
    }

    String customerPhone = resolveCustomerPhone(role, actorIdentifier, command.customerPhone());
    if (role == Role.AGENT && !billPaymentStore.isActiveAgentTerminal(userId, accountId)) {
      throw new UnauthorizedOperationException(
          "POS terminal is inactive or does not belong to this agent");
    }

    BillerAdapter adapter = billerAdapterFactory.getAdapter(billerCode);
    UUID billerId = billPaymentStore.findActiveBillerId(billerCode);
    BigDecimal fee = feeService.calculateFee(billerCode, principal, LocalDate.now(clock));
    BigDecimal total = principal.add(fee);
    Instant now = clock.instant();
    String paymentReference = newPaymentReference();

    UUID transactionId = UUID.randomUUID();
    transactionRepository.saveAndFlush(
        new Transaction(
            transactionId,
            accountId,
            TransactionType.BILL_PAYMENT,
            command.idempotencyKey(),
            principal,
            fee,
            total,
            TransactionStatus.INITIATED,
            now));
    billPaymentStore.insertBillPayment(
        transactionId, billerId, paymentReference, command.billRef(), customerPhone, now);

    Optional<RejectReason> rejection =
        fraudCheckChain.runChecks(
            new PaymentCheckContext(
                userId.toString(), accountId.toString(), principal, command.idempotencyKey()));
    if (rejection.isPresent()) {
      return new PreparedPayment(
          reject(transactionId, paymentReference, rejection.get(), actorId, now), null, null);
    }

    WalletBalance balance = walletOperations.getBalance(accountId);
    if (balance.availableBalance().compareTo(total) < 0) {
      return new PreparedPayment(
          reject(transactionId, paymentReference, RejectReason.INSUFFICIENT_BALANCE, actorId, now),
          null,
          null);
    }

    walletOperations.holdFunds(accountId, transactionId, total, actorId, ACTOR_COMPONENT);

    PaymentState held = PaymentStateMachine.of(PaymentState.INITIATED).onFundsHeld();
    paymentRetryStore.recordTransition(
        transactionId,
        PaymentState.INITIATED,
        held,
        TRIGGER_SUBMISSION,
        "Funds held for bill payment",
        now);

    PaymentState sent = PaymentStateMachine.of(held).onSentToBiller();
    paymentRetryStore.updatePaymentState(transactionId, sent, null, null, now);
    paymentRetryStore.updateTransactionStatus(transactionId, TransactionStatus.IN_PROGRESS.name());
    paymentRetryStore.recordTransition(
        transactionId, held, sent, TRIGGER_SUBMISSION, "Submitted to biller", now);

    return new PreparedPayment(
        new SubmitPaymentResult(paymentReference, sent, null, null, false), adapter, customerPhone);
  }

  private record PreparedPayment(
      SubmitPaymentResult result, BillerAdapter adapter, String customerPhone) {}

  private SubmitPaymentResult replay(Transaction transaction) {
    if (transaction.getTransactionType() != TransactionType.BILL_PAYMENT) {
      throw new IllegalArgumentException(
          "Idempotency key already used for a different transaction type");
    }
    BillPaymentResult existing =
        billPaymentStore
            .findByTransactionId(transaction.getTransactionId())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Bill payment not found for transaction " + transaction.getTransactionId()));
    return new SubmitPaymentResult(
        existing.paymentReference(),
        PaymentState.valueOf(existing.state()),
        existing.billerReference(),
        existing.failureReason(),
        true);
  }

  private SubmitPaymentResult reject(
      UUID transactionId,
      String paymentReference,
      RejectReason reason,
      String actorId,
      Instant now) {
    PaymentState rejected = PaymentStateMachine.of(PaymentState.INITIATED).onRejected();
    paymentRetryStore.updatePaymentState(transactionId, rejected, null, reason.name(), now);
    paymentRetryStore.updateTransactionStatus(transactionId, TransactionStatus.REJECTED.name());
    paymentRetryStore.recordTransition(
        transactionId,
        PaymentState.INITIATED,
        rejected,
        TRIGGER_SUBMISSION,
        "Rejected: " + reason.name(),
        now);
    auditLogger.record(
        actorId,
        ACTOR_COMPONENT,
        "BILL_PAYMENT",
        paymentReference,
        reason.name(),
        "Payment rejected by fraud/limit check: " + reason.name());
    return new SubmitPaymentResult(paymentReference, rejected, null, reason.name(), false);
  }

  private SubmitPaymentResult completeIfSent(
      String paymentReference, BillerPaymentResponse response) {
    Optional<PaymentRecord> lockedOpt =
        paymentRetryStore.findByReferenceForUpdate(paymentReference);
    if (lockedOpt.isEmpty()) {
      return null;
    }
    PaymentRecord locked = lockedOpt.get();
    if (locked.state() != PaymentState.SENT_TO_BILLER) {
      return current(locked);
    }
    return complete(locked, response);
  }

  private SubmitPaymentResult complete(PaymentRecord locked, BillerPaymentResponse response) {
    Instant now = clock.instant();
    PaymentState next = PaymentStateMachine.of(locked.state()).onBillerConfirmed();
    paymentSettlementPort.settleCompleted(locked);
    paymentRetryStore.updatePaymentState(
        locked.transactionId(), next, response.billerReference(), null, now);
    paymentRetryStore.updateTransactionStatus(
        locked.transactionId(), TransactionStatus.COMPLETED.name());
    paymentRetryStore.recordTransition(
        locked.transactionId(),
        locked.state(),
        next,
        TRIGGER_SUBMISSION,
        "Biller confirmed payment",
        now);

    String billerReference =
        response.billerReference() != null ? response.billerReference() : locked.billerReference();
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
    return new SubmitPaymentResult(locked.paymentReference(), next, billerReference, null, false);
  }

  private SubmitPaymentResult refuseIfSent(
      String paymentReference, BillerPaymentResponse response) {
    Optional<PaymentRecord> lockedOpt =
        paymentRetryStore.findByReferenceForUpdate(paymentReference);
    if (lockedOpt.isEmpty()) {
      return null;
    }
    PaymentRecord locked = lockedOpt.get();
    if (locked.state() != PaymentState.SENT_TO_BILLER) {
      return current(locked);
    }
    return refuse(locked, response);
  }

  private SubmitPaymentResult refuse(PaymentRecord locked, BillerPaymentResponse response) {
    Instant now = clock.instant();
    PaymentState failed = PaymentStateMachine.of(locked.state()).onBillerRefused();
    String reasonCode =
        response.errorCode() != null && !response.errorCode().isBlank()
            ? response.errorCode()
            : "BILLER_REFUSED";
    String rawReason =
        response.errorMessage() != null && !response.errorMessage().isBlank()
            ? response.errorMessage()
            : reasonCode;
    String reason = RetryPolicy.truncate(rawReason, RetryPolicy.MAX_REASON_LENGTH);

    paymentSettlementPort.settleRefused(locked, reasonCode, reason);
    paymentRetryStore.updatePaymentState(
        locked.transactionId(), failed, response.billerReference(), reason, now);
    paymentRetryStore.recordTransition(
        locked.transactionId(),
        locked.state(),
        failed,
        TRIGGER_SUBMISSION,
        "Biller refused: " + reason,
        now);

    if (!paymentRetryStore.refundExists(locked.transactionId())) {
      UUID refundTransactionId = paymentRetryStore.insertRefundTransaction(locked, now);
      paymentRetryStore.insertRefund(refundTransactionId, locked.transactionId(), reason, now);
    }

    PaymentState refunded = PaymentStateMachine.of(failed).onHoldReleased();
    paymentRetryStore.updatePaymentState(
        locked.transactionId(), refunded, response.billerReference(), reason, now);
    paymentRetryStore.updateTransactionStatus(
        locked.transactionId(), TransactionStatus.REFUNDED.name());
    paymentRetryStore.recordTransition(
        locked.transactionId(),
        failed,
        refunded,
        TRIGGER_SUBMISSION,
        "Hold released and refunded after biller refusal",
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
    return new SubmitPaymentResult(
        locked.paymentReference(), refunded, response.billerReference(), reason, false);
  }

  private SubmitPaymentResult current(PaymentRecord locked) {
    return new SubmitPaymentResult(
        locked.paymentReference(), locked.state(), locked.billerReference(), null, false);
  }

  private SubmitPaymentResult currentResult(String paymentReference, boolean replay) {
    return paymentRetryStore
        .findByReference(paymentReference)
        .map(payment ->
            new SubmitPaymentResult(
                payment.paymentReference(),
                payment.state(),
                payment.billerReference(),
                null,
                replay))
        .orElseThrow(() -> new IllegalStateException("Payment not found: " + paymentReference));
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

  private String newPaymentReference() {
    for (int attempt = 0; attempt < 10; attempt++) {
      String reference =
          String.format(
              "PAY-%04d-%04d",
              ThreadLocalRandom.current().nextInt(10_000),
              ThreadLocalRandom.current().nextInt(10_000));
      if (!billPaymentStore.paymentReferenceExists(reference)) {
        return reference;
      }
    }
    throw new IllegalStateException("Could not allocate a unique payment reference");
  }

  private static void validate(SubmitPaymentCommand command) {
    if (command == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    if (command.billerCode() == null || command.billerCode().isBlank()) {
      throw new IllegalArgumentException("billerCode must not be blank");
    }
    if (command.billRef() == null
        || command.billRef().isBlank()
        || command.billRef().length() > 100) {
      throw new IllegalArgumentException("billRef must be non-blank and at most 100 characters");
    }
    if (command.idempotencyKey() == null
        || command.idempotencyKey().isBlank()
        || command.idempotencyKey().length() > 128) {
      throw new IllegalArgumentException(
          "idempotencyKey must be non-blank and at most 128 characters");
    }
    if (command.amount() == null || command.amount().signum() <= 0) {
      throw new IllegalArgumentException("amount must be positive");
    }
    if (command.amount().scale() > 2) {
      throw new IllegalArgumentException("amount must have at most 2 decimal places");
    }
  }

  private static BigDecimal normalizeAmount(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static String normalizeBillerCode(String billerCode) {
    return billerCode.trim().toUpperCase(Locale.ROOT);
  }

  private static String resolveCustomerPhone(
      Role role, String actorIdentifier, String requestPhone) {
    if (role == Role.CUSTOMER) {
      validatePhone(actorIdentifier);
      return actorIdentifier;
    }
    if (role == Role.AGENT) {
      validatePhone(requestPhone);
      return requestPhone;
    }
    throw new IllegalArgumentException("Only CUSTOMER and AGENT can submit bill payments");
  }

  private static void validatePhone(String phone) {
    if (phone == null || !phone.matches(PHONE_PATTERN)) {
      throw new IllegalArgumentException(
          "customerPhone must be an 11-digit Egyptian mobile number");
    }
  }

  private static String timeoutReason(BillerPaymentResponse response) {
    if (response == null) {
      return "Biller returned no response";
    }
    if (response.errorMessage() != null && !response.errorMessage().isBlank()) {
      return response.errorMessage();
    }
    if (response.errorCode() != null && !response.errorCode().isBlank()) {
      return response.errorCode();
    }
    return "Biller returned an inconclusive response";
  }

  private static String safeMessage(String message, String fallback) {
    return message == null || message.isBlank() ? fallback : message;
  }
}
