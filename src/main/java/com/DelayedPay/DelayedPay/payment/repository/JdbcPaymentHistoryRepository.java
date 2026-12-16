package com.DelayedPay.DelayedPay.payment.repository;

import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntryType;
import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import com.DelayedPay.DelayedPay.payment.domain.NotificationStatus;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.HoldSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.LedgerEntrySnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.NotificationAttemptSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.NotificationSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot.StateTransitionSnapshot;
import com.DelayedPay.DelayedPay.payment.domain.PaymentInitiator;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPaymentHistoryRepository implements PaymentHistoryRepository {

  private static final String FIND_BILL_PAYMENT_SQL =
      """
      SELECT bp.transaction_id,
             bp.payment_reference,
             bp.customer_phone,
             bp.biller_reference,
             bp.state,
             bp.updated_at,
             b.name AS biller_name,
             t.principal_amount,
             t.fee_amount,
             t.total_amount,
             t.created_at,
             pt.agent_id,
             pt.terminal_id
      FROM bill_payments bp
      JOIN transactions t ON t.transaction_id = bp.transaction_id
      JOIN billers b ON b.biller_id = bp.biller_id
      LEFT JOIN pos_terminals pt ON pt.account_id = t.account_id
      WHERE LOWER(bp.payment_reference) = LOWER(?)
      """;

  private static final String FIND_HOLD_SQL =
      """
      SELECT status, amount, created_at, resolved_at
      FROM payment_holds
      WHERE bill_payment_transaction_id = ?
      """;

  private static final String FIND_TIMELINE_SQL =
      """
      SELECT from_state, to_state, occurred_at, "trigger", reason
      FROM payment_state_transitions
      WHERE bill_payment_transaction_id = ?
      ORDER BY occurred_at ASC, transition_id ASC
      """;

  private static final String FIND_LEDGER_ENTRIES_SQL =
      """
      SELECT entry_id, type, direction, amount, account_id, created_at
      FROM ledger_entries
      WHERE transaction_id = ?
         OR transaction_id IN (
             SELECT transaction_id FROM refunds WHERE bill_payment_transaction_id = ?
         )
      ORDER BY created_at ASC, entry_id ASC
      """;

  private static final String FIND_NOTIFICATIONS_SQL =
      """
      SELECT notification_id, channel, status, attempts, last_attempt_at
      FROM notifications
      WHERE bill_payment_transaction_id = ?
      ORDER BY notification_id ASC
      """;

  private final JdbcTemplate jdbcTemplate;

  public JdbcPaymentHistoryRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public Optional<PaymentHistorySnapshot> findByPaymentReferenceIgnoreCase(
      String paymentReference) {
    List<BillPaymentRow> rows =
        jdbcTemplate.query(
            FIND_BILL_PAYMENT_SQL, (rs, rowNum) -> mapBillPayment(rs), paymentReference);
    if (rows.isEmpty()) {
      return Optional.empty();
    }

    BillPaymentRow row = rows.get(0);
    UUID transactionId = row.transactionId();
    HoldSnapshot hold = findHold(transactionId);
    List<StateTransitionSnapshot> timeline = findTimeline(transactionId);
    List<LedgerEntrySnapshot> ledgerEntries = findLedgerEntries(transactionId);
    List<NotificationSnapshot> notifications = findNotifications(transactionId);

    PaymentInitiator initiator =
        row.agentId() != null ? PaymentInitiator.AGENT_TERMINAL : PaymentInitiator.CUSTOMER_APP;
    UUID agentId = initiator == PaymentInitiator.AGENT_TERMINAL ? row.agentId() : null;
    UUID posTerminalId = initiator == PaymentInitiator.AGENT_TERMINAL ? row.terminalId() : null;
    BigDecimal agentCommission =
        initiator == PaymentInitiator.AGENT_TERMINAL ? sumAgentCommission(ledgerEntries) : null;

    return Optional.of(
        new PaymentHistorySnapshot(
            row.paymentReference(),
            row.billerName(),
            row.principalAmount(),
            row.feeAmount(),
            row.totalAmount(),
            row.state(),
            row.updatedAt(),
            initiator,
            row.createdAt(),
            row.customerPhone(),
            row.billerReference(),
            agentId,
            posTerminalId,
            agentCommission,
            hold,
            timeline,
            ledgerEntries,
            notifications));
  }

  private static BillPaymentRow mapBillPayment(ResultSet rs) throws SQLException {
    return new BillPaymentRow(
        rs.getObject("transaction_id", UUID.class),
        rs.getString("payment_reference"),
        rs.getString("biller_name"),
        rs.getBigDecimal("principal_amount"),
        rs.getBigDecimal("fee_amount"),
        rs.getBigDecimal("total_amount"),
        PaymentState.valueOf(rs.getString("state")),
        getInstant(rs, "updated_at"),
        getInstant(rs, "created_at"),
        rs.getString("customer_phone"),
        rs.getString("biller_reference"),
        rs.getObject("agent_id", UUID.class),
        rs.getObject("terminal_id", UUID.class));
  }

  private HoldSnapshot findHold(UUID transactionId) {
    List<HoldSnapshot> holds =
        jdbcTemplate.query(
            FIND_HOLD_SQL,
            (rs, rowNum) ->
                new HoldSnapshot(
                    HoldStatus.valueOf(rs.getString("status")),
                    rs.getBigDecimal("amount"),
                    getInstant(rs, "created_at"),
                    getInstant(rs, "resolved_at")),
            transactionId);
    return holds.isEmpty() ? null : holds.get(0);
  }

  private List<StateTransitionSnapshot> findTimeline(UUID transactionId) {
    return jdbcTemplate.query(
        FIND_TIMELINE_SQL,
        (rs, rowNum) -> {
          String fromState = rs.getString("from_state");
          return new StateTransitionSnapshot(
              fromState == null ? null : PaymentState.valueOf(fromState),
              PaymentState.valueOf(rs.getString("to_state")),
              getInstant(rs, "occurred_at"),
              rs.getString("trigger"),
              rs.getString("reason"));
        },
        transactionId);
  }

  private List<LedgerEntrySnapshot> findLedgerEntries(UUID transactionId) {
    return jdbcTemplate.query(
        FIND_LEDGER_ENTRIES_SQL,
        (rs, rowNum) ->
            new LedgerEntrySnapshot(
                rs.getObject("entry_id", UUID.class),
                rs.getString("type"),
                EntryDirection.valueOf(rs.getString("direction")),
                rs.getBigDecimal("amount"),
                rs.getObject("account_id", UUID.class),
                getInstant(rs, "created_at")),
        transactionId,
        transactionId);
  }

  private List<NotificationSnapshot> findNotifications(UUID transactionId) {
    return jdbcTemplate.query(
        FIND_NOTIFICATIONS_SQL,
        (rs, rowNum) -> {
          NotificationChannel channel = NotificationChannel.valueOf(rs.getString("channel"));
          NotificationStatus finalStatus = NotificationStatus.valueOf(rs.getString("status"));
          int attemptCount = rs.getInt("attempts");
          Instant lastAttemptAt = getInstant(rs, "last_attempt_at");
          return new NotificationSnapshot(
              channel, finalStatus, buildAttempts(attemptCount, finalStatus, lastAttemptAt));
        },
        transactionId);
  }

  private static List<NotificationAttemptSnapshot> buildAttempts(
      int attemptCount, NotificationStatus finalStatus, Instant lastAttemptAt) {
    List<NotificationAttemptSnapshot> attempts = new ArrayList<>();
    for (int attemptNumber = 1; attemptNumber <= attemptCount; attemptNumber++) {
      NotificationStatus status;
      if (finalStatus == NotificationStatus.DELIVERED) {
        status =
            attemptNumber == attemptCount
                ? NotificationStatus.DELIVERED
                : NotificationStatus.UNDELIVERED;
      } else if (finalStatus == NotificationStatus.UNDELIVERED) {
        status = NotificationStatus.UNDELIVERED;
      } else {
        status = NotificationStatus.PENDING;
      }
      attempts.add(new NotificationAttemptSnapshot(attemptNumber, lastAttemptAt, status));
    }
    return attempts;
  }

  private static BigDecimal sumAgentCommission(List<LedgerEntrySnapshot> ledgerEntries) {
    return ledgerEntries.stream()
        .filter(entry -> LedgerEntryType.AGENT_COMMISSION.name().equals(entry.type()))
        .filter(entry -> entry.direction() == EntryDirection.CREDIT)
        .map(LedgerEntrySnapshot::amount)
        .filter(Objects::nonNull)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(2, RoundingMode.HALF_UP);
  }

  private static Instant getInstant(ResultSet rs, String column) throws SQLException {
    OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }

  private record BillPaymentRow(
      UUID transactionId,
      String paymentReference,
      String billerName,
      BigDecimal principalAmount,
      BigDecimal feeAmount,
      BigDecimal totalAmount,
      PaymentState state,
      Instant updatedAt,
      Instant createdAt,
      String customerPhone,
      String billerReference,
      UUID agentId,
      UUID terminalId) {}
}
