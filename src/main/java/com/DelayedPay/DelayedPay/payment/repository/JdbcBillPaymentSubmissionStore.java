package com.DelayedPay.DelayedPay.payment.repository;

import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

public class JdbcBillPaymentSubmissionStore {

  public record BillPaymentResult(
      String paymentReference, String state, String billerReference, String failureReason) {}

  private static final String FIND_BILLER_SQL =
      "SELECT biller_id, is_active FROM billers WHERE code = ?";

  private static final String ACTIVE_AGENT_TERMINAL_SQL =
      "SELECT COUNT(*) FROM pos_terminals"
          + " WHERE account_id = ? AND agent_id = ? AND is_active = TRUE";

  private static final String INSERT_BILL_PAYMENT_SQL =
      """
      INSERT INTO bill_payments
          (transaction_id, biller_id, payment_reference, bill_ref, subscriber_account,
           customer_phone, state, updated_at)
      VALUES (?, ?, ?, ?, ?, ?, 'INITIATED', ?)
      """;

  private static final String FIND_RESULT_SQL =
      """
      SELECT payment_reference, state, biller_reference, failure_reason
      FROM bill_payments
      WHERE transaction_id = ?
      """;

  private static final String REFERENCE_EXISTS_SQL =
      "SELECT COUNT(*) FROM bill_payments WHERE payment_reference = ?";

  private final JdbcTemplate jdbcTemplate;

  public JdbcBillPaymentSubmissionStore(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  public UUID findActiveBillerId(String billerCode) {
    List<BillerRow> rows =
        jdbcTemplate.query(
            FIND_BILLER_SQL,
            (rs, rowNum) ->
                new BillerRow(rs.getObject("biller_id", UUID.class), rs.getBoolean("is_active")),
            billerCode);
    BillerRow biller =
        rows.stream().findFirst().orElseThrow(() -> new BillerNotFoundException(billerCode));
    if (!biller.active()) {
      throw new BillerDisabledException(billerCode);
    }
    return biller.billerId();
  }

  public boolean isActiveAgentTerminal(UUID agentUserId, UUID accountId) {
    Integer count =
        jdbcTemplate.queryForObject(
            ACTIVE_AGENT_TERMINAL_SQL, Integer.class, accountId, agentUserId);
    return count != null && count > 0;
  }

  public void insertBillPayment(
      UUID transactionId,
      UUID billerId,
      String paymentReference,
      String billRef,
      String customerPhone,
      Instant now) {
    jdbcTemplate.update(
        INSERT_BILL_PAYMENT_SQL,
        transactionId,
        billerId,
        paymentReference,
        billRef,
        billRef,
        customerPhone,
        OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
  }

  public Optional<BillPaymentResult> findByTransactionId(UUID transactionId) {
    return jdbcTemplate
        .query(
            FIND_RESULT_SQL,
            (rs, rowNum) ->
                new BillPaymentResult(
                    rs.getString("payment_reference"),
                    rs.getString("state"),
                    rs.getString("biller_reference"),
                    rs.getString("failure_reason")),
            transactionId)
        .stream()
        .findFirst();
  }

  public boolean paymentReferenceExists(String paymentReference) {
    Integer count =
        jdbcTemplate.queryForObject(REFERENCE_EXISTS_SQL, Integer.class, paymentReference);
    return count != null && count > 0;
  }

  private record BillerRow(UUID billerId, boolean active) {}
}
