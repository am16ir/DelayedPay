package com.DelayedPay.DelayedPay.payment.domain;

import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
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

  public static final String CAIRO_TIMESTAMP_PATTERN = "yyyy-MM-dd'T'HH:mm:ssXXX";
  public static final String CAIRO_TIMEZONE = "Africa/Cairo";

  public record Header(
      String paymentReference,
      String billerName,
      BigDecimal principalAmount,
      BigDecimal feeAmount,
      BigDecimal totalAmount,
      PaymentState currentState,
      @JsonFormat(pattern = CAIRO_TIMESTAMP_PATTERN, timezone = CAIRO_TIMEZONE) Instant asOf,
      PaymentInitiator initiator,
      @JsonFormat(pattern = CAIRO_TIMESTAMP_PATTERN, timezone = CAIRO_TIMEZONE) Instant createdAt,
      String customerPhoneMasked,
      String billerReference,
      UUID agentId,
      UUID posTerminalId,
      String agentCommission) {}

  public record Hold(
      HoldStatus status,
      BigDecimal amount,
      @JsonFormat(pattern = CAIRO_TIMESTAMP_PATTERN, timezone = CAIRO_TIMEZONE) Instant createdAt,
      @JsonFormat(pattern = CAIRO_TIMESTAMP_PATTERN, timezone = CAIRO_TIMEZONE)
          Instant resolvedAt) {}

  public record TimelineEntry(
      PaymentState fromState,
      PaymentState toState,
      @JsonFormat(pattern = CAIRO_TIMESTAMP_PATTERN, timezone = CAIRO_TIMEZONE) Instant occurredAt,
      String trigger,
      String reason) {}

  public record LedgerEntry(
      UUID entryId,
      String type,
      EntryDirection direction,
      BigDecimal amount,
      UUID targetAccountId,
      @JsonFormat(pattern = CAIRO_TIMESTAMP_PATTERN, timezone = CAIRO_TIMEZONE)
          Instant createdAt) {}

  public record Notification(
      NotificationChannel channel,
      NotificationStatus finalStatus,
      List<NotificationAttempt> attempts) {}

  public record NotificationAttempt(
      int attemptNumber,
      @JsonFormat(pattern = CAIRO_TIMESTAMP_PATTERN, timezone = CAIRO_TIMEZONE) Instant occurredAt,
      NotificationStatus status) {}
}
