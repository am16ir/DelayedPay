package com.DelayedPay.DelayedPay.fraud.infrastructure;

import com.DelayedPay.DelayedPay.fraud.domain.AccountStatusLookup;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcAccountStatusLookup implements AccountStatusLookup {

  private final JdbcTemplate jdbcTemplate;

  public JdbcAccountStatusLookup(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public boolean isBlocked(String userId) {
    List<Boolean> rows =
        jdbcTemplate.query(
            "SELECT is_manually_blocked FROM users WHERE user_id = ?",
            (rs, rowNum) -> rs.getBoolean("is_manually_blocked"),
            UUID.fromString(userId));
    return rows.isEmpty() || rows.get(0);
  }
}
