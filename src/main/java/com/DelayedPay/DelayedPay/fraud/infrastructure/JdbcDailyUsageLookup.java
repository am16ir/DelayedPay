package com.DelayedPay.DelayedPay.fraud.infrastructure;

import com.DelayedPay.DelayedPay.fraud.domain.DailyUsageLookup;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfig;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfigProvider;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcDailyUsageLookup implements DailyUsageLookup {

  private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

  private static final String ACCOUNT_KIND_SQL =
      """
      SELECT fa.account_type, c.tier
      FROM financial_accounts fa
      LEFT JOIN wallets w ON w.account_id = fa.account_id
      LEFT JOIN customers c ON c.user_id = w.customer_id
      WHERE fa.account_id = ?
      """;

  private static final String USED_TODAY_SQL =
      """
      SELECT COALESCE(SUM(t.principal_amount), 0)
      FROM transactions t
      JOIN bill_payments bp ON bp.transaction_id = t.transaction_id
      WHERE t.account_id = ?
        AND t.created_at >= ?
        AND bp.state IN ('FUNDS_HELD', 'SENT_TO_BILLER', 'UNKNOWN', 'COMPLETED')
      """;

  private record AccountKind(String type, String tier) {}

  private final JdbcTemplate jdbcTemplate;
  private final LimitConfigProvider limits;

  public JdbcDailyUsageLookup(JdbcTemplate jdbcTemplate, LimitConfigProvider limits) {
    this.jdbcTemplate = jdbcTemplate;
    this.limits = limits;
  }

  @Override
  public BigDecimal dailyLimit(String accountId) {
    List<AccountKind> rows =
        jdbcTemplate.query(
            ACCOUNT_KIND_SQL,
            (rs, rowNum) -> new AccountKind(rs.getString("account_type"), rs.getString("tier")),
            UUID.fromString(accountId));
    if (rows.isEmpty()) {
      throw new IllegalStateException("Unknown account: " + accountId);
    }

    AccountKind kind = rows.get(0);
    LimitConfig config = limits.current();
    if ("POS_TERMINAL".equals(kind.type())) {
      return config.terminalDailyLimit();
    }
    return "VERIFIED".equals(kind.tier()) ? config.verifiedDailyLimit() : config.basicDailyLimit();
  }

  @Override
  public BigDecimal usedToday(String accountId) {
    Timestamp startOfCairoDay =
        Timestamp.from(LocalDate.now(CAIRO).atStartOfDay(CAIRO).toInstant());
    return jdbcTemplate.queryForObject(
        USED_TODAY_SQL, BigDecimal.class, UUID.fromString(accountId), startOfCairoDay);
  }
}
