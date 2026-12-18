package com.DelayedPay.DelayedPay.payment.retry.adapter;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

public class JdbcPaymentRetryStore implements PaymentRetryStore {

  public static final String TRIGGER_RETRY_SCHEDULER = "RETRY_SCHEDULER";
  public static final String TRIGGER_BILLER_TIMEOUT = "BILLER_TIMEOUT";
  public static final String TRIGGER_RECONCILIATION = "RECONCILIATION";

  private static final String BASE_FIND_SQL =
      """
      SELECT bp.transaction_id,
             t.account_id,
             fa.account_type,
             b.code AS biller_code,
             bp.payment_reference,
             bp.customer_phone,
             bp.biller_reference,
             t.principal_amount,
             t.fee_amount,
             t.total_amount,
             bp.state,
             (SELECT MAX(pst.occurred_at)
              FROM payment_state_transitions pst
              WHERE pst.bill_payment_transaction_id = bp.transaction_id
                AND pst.to_state = 'UNKNOWN'
                AND (pst.from_state IS NULL OR pst.from_state <> 'UNKNOWN')) AS unknown_at,
             (SELECT COUNT(*)
              FROM payment_state_transitions pst
              WHERE pst.bill_payment_transaction_id = bp.transaction_id
                AND pst.from_state = 'UNKNOWN'
                AND pst.to_state = 'UNKNOWN'
                AND pst."trigger" = 'RETRY_SCHEDULER') AS completed_retry_attempts
      FROM bill_payments bp
      JOIN transactions t ON t.transaction_id = bp.transaction_id
      JOIN financial_accounts fa ON fa.account_id = t.account_id
      JOIN billers b ON b.biller_id = bp.biller_id
      WHERE bp.payment_reference = ?
      """;

  private static final String FIND_FOR_UPDATE_SQL = BASE_FIND_SQL + "\nFOR UPDATE OF bp";

  private static final String UPDATE_PAYMENT_STATE_SQL =
      """
      UPDATE bill_payments
      SET state = ?,
          biller_reference = COALESCE(?, biller_reference),
          failure_reason = ?,
          updated_at = ?
      WHERE transaction_id = ?
      """;

  private static final String UPDATE_TRANSACTION_STATUS_SQL =
      "UPDATE transactions SET status = ? WHERE transaction_id = ?";

  private static final String INSERT_TRANSITION_SQL =
      """
      INSERT INTO payment_state_transitions
          (transition_id, bill_payment_transaction_id, from_state, to_state, occurred_at, "trigger", reason)
      VALUES (?, ?, ?, ?, ?, ?, ?)
      """;

  private static final String COUNT_REFUND_SQL =
      "SELECT COUNT(*) FROM refunds WHERE bill_payment_transaction_id = ?";

  private static final String INSERT_REFUND_TX_SQL =
      """
      INSERT INTO transactions
          (transaction_id, account_id, transaction_type, idempotency_key,
           principal_amount, fee_amount, total_amount, status, created_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
      """;

  private static final String INSERT_REFUND_SQL =
      """
      INSERT INTO refunds
          (transaction_id, bill_payment_transaction_id, refund_reason, refunded_at)
      VALUES (?, ?, ?, ?)
      """;

  private final JdbcTemplate jdbcTemplate;

  public JdbcPaymentRetryStore(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public Optional<PaymentRecord> findByReference(String paymentReference) {
    List<PaymentRecord> rows =
        jdbcTemplate.query(BASE_FIND_SQL, (rs, rowNum) -> mapRow(rs), paymentReference);
    return rows.stream().findFirst();
  }

  @Override
  public Optional<PaymentRecord> findByReferenceForUpdate(String paymentReference) {
    List<PaymentRecord> rows =
        jdbcTemplate.query(FIND_FOR_UPDATE_SQL, (rs, rowNum) -> mapRow(rs), paymentReference);
    return rows.stream().findFirst();
  }

  @Override
  public void updatePaymentState(
      UUID transactionId,
      PaymentState state,
      String billerReference,
      String failureReason,
      Instant updatedAt) {
    jdbcTemplate.update(
        UPDATE_PAYMENT_STATE_SQL,
        state.name(),
        RetryPolicy.truncate(billerReference, RetryPolicy.MAX_BILLER_REF_LENGTH),
        RetryPolicy.truncate(failureReason, RetryPolicy.MAX_REASON_LENGTH),
        OffsetDateTime.ofInstant(updatedAt, ZoneOffset.UTC),
        transactionId);
  }

  @Override
  public void updateTransactionStatus(UUID transactionId, String status) {
    jdbcTemplate.update(UPDATE_TRANSACTION_STATUS_SQL, status, transactionId);
  }

  @Override
  public void recordTransition(
      UUID transactionId,
      PaymentState fromState,
      PaymentState toState,
      String trigger,
      String reason,
      Instant occurredAt) {
    jdbcTemplate.update(
        INSERT_TRANSITION_SQL,
        UUID.randomUUID(),
        transactionId,
        fromState == null ? null : fromState.name(),
        toState.name(),
        OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC),
        trigger,
        RetryPolicy.truncate(reason, RetryPolicy.MAX_REASON_LENGTH));
  }

  @Override
  public boolean refundExists(UUID billPaymentTransactionId) {
    Integer count =
        jdbcTemplate.queryForObject(COUNT_REFUND_SQL, Integer.class, billPaymentTransactionId);
    return count != null && count > 0;
  }

  @Override
  public UUID insertRefundTransaction(PaymentRecord payment, Instant occurredAt) {
    UUID refundTransactionId = UUID.randomUUID();
    String idempotencyKey = RetryPolicy.truncate("REFUND:" + payment.paymentReference(), 128);
    jdbcTemplate.update(
        INSERT_REFUND_TX_SQL,
        refundTransactionId,
        payment.accountId(),
        "REFUND",
        idempotencyKey,
        payment.principalAmount(),
        payment.feeAmount(),
        payment.totalAmount(),
        "REFUNDED",
        OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC));
    return refundTransactionId;
  }

  @Override
  public void insertRefund(
      UUID refundTransactionId, UUID billPaymentTransactionId, String reason, Instant refundedAt) {
    jdbcTemplate.update(
        INSERT_REFUND_SQL,
        refundTransactionId,
        billPaymentTransactionId,
        RetryPolicy.truncate(reason, RetryPolicy.MAX_REASON_LENGTH),
        OffsetDateTime.ofInstant(refundedAt, ZoneOffset.UTC));
  }

  private static PaymentRecord mapRow(ResultSet rs) throws SQLException {
    OffsetDateTime unknownAt = rs.getObject("unknown_at", OffsetDateTime.class);
    return new PaymentRecord(
        rs.getObject("transaction_id", UUID.class),
        rs.getObject("account_id", UUID.class),
        rs.getString("account_type"),
        rs.getString("biller_code"),
        rs.getString("payment_reference"),
        rs.getString("customer_phone"),
        rs.getString("biller_reference"),
        rs.getBigDecimal("principal_amount"),
        rs.getBigDecimal("fee_amount"),
        rs.getBigDecimal("total_amount"),
        PaymentState.valueOf(rs.getString("state")),
        unknownAt == null ? null : unknownAt.toInstant(),
        rs.getInt("completed_retry_attempts"));
  }
}
