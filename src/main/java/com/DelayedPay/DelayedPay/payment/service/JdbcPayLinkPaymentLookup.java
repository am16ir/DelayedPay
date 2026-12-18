package com.DelayedPay.DelayedPay.payment.service;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;
import com.DelayedPay.DelayedPay.reconciliation.service.PayLinkPaymentLookup;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPayLinkPaymentLookup implements PayLinkPaymentLookup {

  private static final ZoneId CAIRO_ZONE = ZoneId.of("Africa/Cairo");

  private static final String FIND_FOR_DATE_SQL =
      """
      SELECT bp.payment_reference,
             b.code AS biller_code,
             bp.state,
             t.principal_amount
      FROM bill_payments bp
      JOIN transactions t ON t.transaction_id = bp.transaction_id
      JOIN billers b ON b.biller_id = bp.biller_id
      WHERE UPPER(b.code) = :billerCode
        AND t.transaction_type = 'BILL_PAYMENT'
        AND t.created_at >= :startInclusive
        AND t.created_at < :endExclusive
      ORDER BY t.created_at ASC, bp.payment_reference ASC
      """;

  private final NamedParameterJdbcTemplate jdbc;

  public JdbcPayLinkPaymentLookup(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<PayLinkPaymentRecord> findPaymentsForDate(String billerCode, LocalDate date) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("Biller code must not be blank");
    }
    if (date == null) {
      throw new IllegalArgumentException("Date must not be null");
    }

    String normalizedCode = billerCode.trim().toUpperCase(Locale.ROOT);
    OffsetDateTime startInclusive =
        OffsetDateTime.ofInstant(date.atStartOfDay(CAIRO_ZONE).toInstant(), ZoneOffset.UTC);
    OffsetDateTime endExclusive =
        OffsetDateTime.ofInstant(
            date.plusDays(1).atStartOfDay(CAIRO_ZONE).toInstant(), ZoneOffset.UTC);

    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue("billerCode", normalizedCode)
            .addValue("startInclusive", startInclusive)
            .addValue("endExclusive", endExclusive);

    return jdbc.query(
        FIND_FOR_DATE_SQL,
        params,
        (rs, rowNum) ->
            new PayLinkPaymentRecord(
                rs.getString("payment_reference"),
                rs.getString("biller_code"),
                PaymentState.valueOf(rs.getString("state")),
                rs.getBigDecimal("principal_amount")));
  }
}
