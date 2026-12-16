package com.DelayedPay.DelayedPay.payment.domain;

import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Support-facing, read-only payment history returned by US-20. Display-only fields such as {@code
 * billerReference}, {@code agentCommission}, and {@code customerPhoneMasked} already contain the
 * values shown to the support employee.
 */
public record PaymentHistoryView(
    Header header,
    Hold hold,
    List<TimelineEntry> timeline,
    List<LedgerEntry> ledgerEntries,
    List<Notification> notifications) {

  public record Header(
      String paymentReference,
      String billerName,
      BigDecimal principalAmount,
      BigDecimal feeAmount,
      BigDecimal totalAmount,
      PaymentState currentState,
      Instant asOf,
      PaymentInitiator initiator,
      Instant createdAt,
      String customerPhoneMasked,
      String billerReference,
      UUID agentId,
      UUID posTerminalId,
      String agentCommission) {}

  public record Hold(HoldStatus status, BigDecimal amount, Instant createdAt, Instant resolvedAt) {}

  public record TimelineEntry(
      PaymentState fromState,
      PaymentState toState,
      Instant occurredAt,
      String trigger,
      String reason) {}

  public record LedgerEntry(
      UUID entryId,
      String type,
      EntryDirection direction,
      BigDecimal amount,
      UUID targetAccountId,
      Instant createdAt) {}

  public record Notification(
      NotificationChannel channel,
      NotificationStatus finalStatus,
      List<NotificationAttempt> attempts) {}

  public record NotificationAttempt(
      int attemptNumber, Instant occurredAt, NotificationStatus status) {}
}
