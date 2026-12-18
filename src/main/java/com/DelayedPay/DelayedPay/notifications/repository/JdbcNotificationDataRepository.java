package com.DelayedPay.DelayedPay.notifications.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcNotificationDataRepository implements NotificationDataRepository {

  private static final String FIND_PAYMENT_SQL =
      """
      SELECT bp.payment_reference,
             b.name AS biller_name,
             bp.customer_phone,
             t.total_amount,
             bp.state
      FROM bill_payments bp
      JOIN transactions t ON t.transaction_id = bp.transaction_id
      JOIN billers b ON b.biller_id = bp.biller_id
      WHERE bp.transaction_id = ?
      """;

  private final JdbcTemplate jdbcTemplate;

  public JdbcNotificationDataRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public Optional<NotificationPaymentData> findByTransactionId(UUID transactionId) {
    List<NotificationPaymentData> rows =
        jdbcTemplate.query(
            FIND_PAYMENT_SQL,
            (rs, rowNum) ->
                new NotificationPaymentData(
                    rs.getString("payment_reference"),
                    rs.getString("biller_name"),
                    rs.getString("customer_phone"),
                    rs.getBigDecimal("total_amount"),
                    rs.getString("state"),
                    null),
            transactionId);

    return rows.stream().findFirst();
  }
}
