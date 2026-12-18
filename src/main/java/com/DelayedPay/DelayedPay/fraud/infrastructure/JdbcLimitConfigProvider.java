package com.DelayedPay.DelayedPay.fraud.infrastructure;

import com.DelayedPay.DelayedPay.fraud.domain.LimitConfig;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfigProvider;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcLimitConfigProvider implements LimitConfigProvider {

  private final JdbcTemplate jdbcTemplate;

  public JdbcLimitConfigProvider(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public LimitConfig current() {
    List<LimitConfig> rows =
        jdbcTemplate.query(
            "SELECT min_single_payment, max_single_payment, basic_daily_limit,"
                + " verified_daily_limit, terminal_daily_limit"
                + " FROM limit_configs ORDER BY updated_at DESC LIMIT 1",
            (rs, rowNum) ->
                new LimitConfig(
                    rs.getBigDecimal("min_single_payment"),
                    rs.getBigDecimal("max_single_payment"),
                    rs.getBigDecimal("basic_daily_limit"),
                    rs.getBigDecimal("verified_daily_limit"),
                    rs.getBigDecimal("terminal_daily_limit")));
    if (rows.isEmpty()) {
      throw new IllegalStateException("No limit configuration found in limit_configs");
    }
    return rows.get(0);
  }
}
