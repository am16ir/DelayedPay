package com.DelayedPay.DelayedPay.payment.domain;

import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read-model snapshot loaded from persistence for US-20. The payment history service maps this
 * snapshot to the support-facing {@link PaymentHistoryView}.
 */
public record PaymentHistorySnapshot(
    String paymentReference,
    String billerName,
    BigDecimal principalAmount,
    BigDecimal feeAmount,
    BigDecimal totalAmount,
    PaymentState currentState,
    Instant updatedAt,
    PaymentInitiator initiator,
    Instant createdAt,
    String customerPhone,
    String billerReference,
    UUID agentId,
    UUID posTerminalId,
    BigDecimal agentCommission,
    HoldSnapshot hold,
    List<StateTransitionSnapshot> timeline,
    List<LedgerEntrySnapshot> ledgerEntries,
    List<NotificationSnapshot> notifications) {

  public record HoldSnapshot(
      HoldStatus status, BigDecimal amount, Instant createdAt, Instant resolvedAt) {}

  public record StateTransitionSnapshot(
      PaymentState fromState,
      PaymentState toState,
      Instant occurredAt,
      String trigger,
      String reason) {}

  public record LedgerEntrySnapshot(
      UUID entryId,
      String type,
      EntryDirection direction,
      BigDecimal amount,
      UUID targetAccountId,
      Instant createdAt) {}

  public record NotificationSnapshot(
      NotificationChannel channel,
      NotificationStatus finalStatus,
      List<NotificationAttemptSnapshot> attempts) {}

  public record NotificationAttemptSnapshot(
      int attemptNumber, Instant occurredAt, NotificationStatus status) {}
}
