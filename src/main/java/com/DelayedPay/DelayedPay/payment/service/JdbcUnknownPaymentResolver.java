package com.DelayedPay.DelayedPay.payment.service;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.reconciliation.service.UnknownPaymentResolver;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Types;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JdbcUnknownPaymentResolver implements UnknownPaymentResolver {

  private static final int MAX_BILLER_REF_LENGTH = 128;
  private static final int MAX_REASON_LENGTH = 500;

  private static final String LOCK_PAYMENT_SQL =
      """
      SELECT bp.transaction_id,
             b.code AS biller_code,
             fa.account_type,
             t.account_id,
             bp.state,
             bp.biller_reference,
             t.principal_amount,
             t.fee_amount,
             t.total_amount
      FROM bill_payments bp
      JOIN transactions t ON t.transaction_id = bp.transaction_id
      JOIN financial_accounts fa ON fa.account_id = t.account_id
      JOIN billers b ON b.biller_id = bp.biller_id
      WHERE bp.payment_reference = :paymentReference
      FOR UPDATE OF bp
      """;

  private static final String LOCK_HOLD_SQL =
      """
      SELECT hold_id, amount, status
      FROM payment_holds
      WHERE bill_payment_transaction_id = :transactionId
      FOR UPDATE
      """;

  private static final String LATEST_COMMISSION_RATE_SQL =
      """
      SELECT commission_rate
      FROM fee_configs
      ORDER BY updated_at DESC
      LIMIT 1
      """;

  private static final String UPDATE_BILL_PAYMENT_COMPLETED_SQL =
      """
      UPDATE bill_payments
      SET state = 'COMPLETED',
          biller_reference = COALESCE(:billerReference, biller_reference),
          failure_reason = NULL,
          updated_at = :updatedAt
      WHERE transaction_id = :transactionId
      """;

  private static final String UPDATE_BILL_PAYMENT_FAILED_SQL =
      """
      UPDATE bill_payments
      SET state = 'FAILED',
          failure_reason = :failureReason,
          updated_at = :updatedAt
      WHERE transaction_id = :transactionId
      """;

  private static final String UPDATE_TRANSACTION_STATUS_SQL =
      """
      UPDATE transactions
      SET status = :status
      WHERE transaction_id = :transactionId
      """;

  private static final String INSERT_STATE_TRANSITION_SQL =
      """
      INSERT INTO payment_state_transitions
          (transition_id, bill_payment_transaction_id, from_state, to_state, occurred_at, trigger, reason)
      VALUES
          (:transitionId, :transactionId, :fromState, :toState, :occurredAt, :trigger, :reason)
      """;

  private static final String RESOLVE_HOLD_SQL =
      """
      UPDATE payment_holds
      SET status = :newStatus,
          resolved_at = :resolvedAt
      WHERE hold_id = :holdId
        AND status = 'ACTIVE'
      """;

  private static final String INSERT_LEDGER_ENTRY_SQL =
      """
      INSERT INTO ledger_entries
          (entry_id, account_id, transaction_id, reversal_of_entry_id, type, direction, amount, created_at)
      VALUES
          (:entryId, :accountId, :transactionId, NULL, :type, :direction, :amount, :createdAt)
      """;

  private final NamedParameterJdbcTemplate jdbc;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public JdbcUnknownPaymentResolver(
      NamedParameterJdbcTemplate jdbc, AuditLogger auditLogger, Clock clock) {
    this.jdbc = jdbc;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Override
  @Transactional
  public void confirmFromSettlement(String paymentReference, String billerReference) {
    String ref = requireNonBlank(paymentReference, "paymentReference");
    String normalizedBillerRef = normalizeBillerReference(billerReference);

    LockedPayment payment = lockPayment(ref);
    if (!"UNKNOWN".equals(payment.state())) {
      return;
    }

    LockedHold hold = lockActiveHold(payment.transactionId(), ref);
    BigDecimal principal = scaleMoney(payment.principalAmount());
    BigDecimal fee = scaleMoney(payment.feeAmount());
    BigDecimal total = scaleMoney(payment.totalAmount());
    if (scaleMoney(hold.amount()).compareTo(total) != 0) {
      throw new IllegalStateException(
          "Active hold amount " + hold.amount() + " does not match total " + total + " for " + ref);
    }

    OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);

    jdbc.update(
        UPDATE_BILL_PAYMENT_COMPLETED_SQL,
        new MapSqlParameterSource()
            .addValue("billerReference", normalizedBillerRef, Types.VARCHAR)
            .addValue("updatedAt", now)
            .addValue("transactionId", payment.transactionId()));

    updateTransactionStatus(payment.transactionId(), "COMPLETED");
    insertTransition(
        payment.transactionId(),
        "UNKNOWN",
        "COMPLETED",
        now,
        "RECONCILIATION_SETTLED",
        "Confirmed settled in biller settlement file");
    resolveHold(hold.holdId(), "CAPTURED", now, ref);

    String resolvedBillerRef =
        normalizedBillerRef != null ? normalizedBillerRef : payment.billerReference();

    UUID billEntryId =
        insertLedgerEntry(
            payment.accountId(), payment.transactionId(), "BILL_PAYMENT", "DEBIT", principal, now);
    auditLogger.record(
        "SYSTEM",
        "RECONCILIATION",
        "BILL_PAYMENT",
        ref,
        billEntryId,
        hold.holdId(),
        "SETTLEMENT_PAYMENT_CONFIRMED",
        "biller="
            + payment.billerCode()
            + ",fromState=UNKNOWN,toState=COMPLETED,amount="
            + principal.toPlainString()
            + ",total="
            + total.toPlainString()
            + ",billerReference="
            + resolvedBillerRef);

    if (fee.compareTo(BigDecimal.ZERO) > 0) {
      UUID feeEntryId =
          insertLedgerEntry(
              payment.accountId(), payment.transactionId(), "SERVICE_FEE", "DEBIT", fee, now);
      auditLogger.record(
          "SYSTEM",
          "RECONCILIATION",
          "BILL_PAYMENT",
          ref,
          feeEntryId,
          null,
          "SERVICE_FEE_CAPTURED",
          "biller=" + payment.billerCode() + ",amount=" + fee.toPlainString());

      if ("POS_TERMINAL".equals(payment.accountType())) {
        BigDecimal commissionRate = loadCommissionRate();
        BigDecimal commission = fee.multiply(commissionRate).setScale(2, RoundingMode.HALF_UP);
        if (commission.compareTo(BigDecimal.ZERO) > 0) {
          UUID commissionEntryId =
              insertLedgerEntry(
                  payment.accountId(),
                  payment.transactionId(),
                  "AGENT_COMMISSION",
                  "CREDIT",
                  commission,
                  now);
          auditLogger.record(
              "SYSTEM",
              "RECONCILIATION",
              "BILL_PAYMENT",
              ref,
              commissionEntryId,
              null,
              "AGENT_COMMISSION_CREDITED",
              "biller="
                  + payment.billerCode()
                  + ",amount="
                  + commission.toPlainString()
                  + ",rate="
                  + commissionRate.toPlainString());
        }
      }
    }
  }

  @Override
  @Transactional
  public void failFromSettlement(String paymentReference, String reason) {
    String ref = requireNonBlank(paymentReference, "paymentReference");
    String normalizedReason =
        reason == null || reason.isBlank()
            ? "Failed during settlement reconciliation"
            : truncate(reason.trim(), MAX_REASON_LENGTH);

    LockedPayment payment = lockPayment(ref);
    if (!"UNKNOWN".equals(payment.state())) {
      return;
    }

    LockedHold hold = lockActiveHold(payment.transactionId(), ref);
    OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);

    jdbc.update(
        UPDATE_BILL_PAYMENT_FAILED_SQL,
        new MapSqlParameterSource()
            .addValue("failureReason", normalizedReason)
            .addValue("updatedAt", now)
            .addValue("transactionId", payment.transactionId()));

    updateTransactionStatus(payment.transactionId(), "FAILED");
    insertTransition(
        payment.transactionId(),
        "UNKNOWN",
        "FAILED",
        now,
        "RECONCILIATION_FAILED",
        normalizedReason);
    resolveHold(hold.holdId(), "RELEASED", now, ref);

    auditLogger.record(
        "SYSTEM",
        "RECONCILIATION",
        "BILL_PAYMENT",
        ref,
        null,
        hold.holdId(),
        "SETTLEMENT_PAYMENT_FAILED",
        "biller="
            + payment.billerCode()
            + ",fromState=UNKNOWN,toState=FAILED,releasedHoldAmount="
            + scaleMoney(hold.amount()).toPlainString()
            + ",reason="
            + normalizedReason);
  }

  private LockedPayment lockPayment(String paymentReference) {
    List<LockedPayment> rows =
        jdbc.query(
            LOCK_PAYMENT_SQL,
            new MapSqlParameterSource("paymentReference", paymentReference),
            (rs, rowNum) ->
                new LockedPayment(
                    rs.getObject("transaction_id", UUID.class),
                    rs.getString("biller_code"),
                    rs.getString("account_type"),
                    rs.getObject("account_id", UUID.class),
                    rs.getString("state"),
                    rs.getString("biller_reference"),
                    rs.getBigDecimal("principal_amount"),
                    rs.getBigDecimal("fee_amount"),
                    rs.getBigDecimal("total_amount")));
    if (rows.isEmpty()) {
      throw new IllegalStateException("Bill payment not found: " + paymentReference);
    }
    return rows.get(0);
  }

  private LockedHold lockActiveHold(UUID transactionId, String paymentReference) {
    List<LockedHold> rows =
        jdbc.query(
            LOCK_HOLD_SQL,
            new MapSqlParameterSource("transactionId", transactionId),
            (rs, rowNum) ->
                new LockedHold(
                    rs.getObject("hold_id", UUID.class),
                    rs.getBigDecimal("amount"),
                    rs.getString("status")));
    if (rows.isEmpty()) {
      throw new IllegalStateException("Payment hold not found for " + paymentReference);
    }
    LockedHold hold = rows.get(0);
    if (!"ACTIVE".equals(hold.status())) {
      throw new IllegalStateException(
          "Expected ACTIVE hold for " + paymentReference + " but found " + hold.status());
    }
    return hold;
  }

  private BigDecimal loadCommissionRate() {
    List<BigDecimal> rates =
        jdbc.query(
            LATEST_COMMISSION_RATE_SQL,
            new MapSqlParameterSource(),
            (rs, rowNum) -> rs.getBigDecimal("commission_rate"));
    if (rates.isEmpty() || rates.get(0) == null) {
      throw new IllegalStateException("Missing fee_configs row for commission_rate");
    }
    return rates.get(0);
  }

  private void updateTransactionStatus(UUID transactionId, String status) {
    int updated =
        jdbc.update(
            UPDATE_TRANSACTION_STATUS_SQL,
            new MapSqlParameterSource()
                .addValue("status", status)
                .addValue("transactionId", transactionId));
    if (updated != 1) {
      throw new IllegalStateException("Failed to update transaction status for " + transactionId);
    }
  }

  private void insertTransition(
      UUID transactionId,
      String fromState,
      String toState,
      OffsetDateTime occurredAt,
      String trigger,
      String reason) {
    jdbc.update(
        INSERT_STATE_TRANSITION_SQL,
        new MapSqlParameterSource()
            .addValue("transitionId", UUID.randomUUID())
            .addValue("transactionId", transactionId)
            .addValue("fromState", fromState)
            .addValue("toState", toState)
            .addValue("occurredAt", occurredAt)
            .addValue("trigger", trigger)
            .addValue("reason", truncate(reason, MAX_REASON_LENGTH)));
  }

  private void resolveHold(UUID holdId, String newStatus, OffsetDateTime now, String ref) {
    int updated =
        jdbc.update(
            RESOLVE_HOLD_SQL,
            new MapSqlParameterSource()
                .addValue("newStatus", newStatus)
                .addValue("resolvedAt", now)
                .addValue("holdId", holdId));
    if (updated != 1) {
      throw new IllegalStateException("Failed to mark hold " + newStatus + " for " + ref);
    }
  }

  private UUID insertLedgerEntry(
      UUID accountId,
      UUID transactionId,
      String type,
      String direction,
      BigDecimal amount,
      OffsetDateTime createdAt) {
    UUID entryId = UUID.randomUUID();
    jdbc.update(
        INSERT_LEDGER_ENTRY_SQL,
        new MapSqlParameterSource()
            .addValue("entryId", entryId)
            .addValue("accountId", accountId)
            .addValue("transactionId", transactionId)
            .addValue("type", type)
            .addValue("direction", direction)
            .addValue("amount", amount)
            .addValue("createdAt", createdAt));
    return entryId;
  }

  private String requireNonBlank(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(fieldName + " must not be blank");
    }
    return value.trim();
  }

  private String normalizeBillerReference(String billerReference) {
    if (billerReference == null || billerReference.isBlank()) {
      return null;
    }
    String trimmed = billerReference.trim();
    if (trimmed.length() > MAX_BILLER_REF_LENGTH) {
      throw new IllegalArgumentException(
          "billerReference exceeds " + MAX_BILLER_REF_LENGTH + " chars");
    }
    return trimmed;
  }

  private BigDecimal scaleMoney(BigDecimal value) {
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  private String truncate(String value, int maxLength) {
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }

  private record LockedPayment(
      UUID transactionId,
      String billerCode,
      String accountType,
      UUID accountId,
      String state,
      String billerReference,
      BigDecimal principalAmount,
      BigDecimal feeAmount,
      BigDecimal totalAmount) {}

  private record LockedHold(UUID holdId, BigDecimal amount, String status) {}
}
