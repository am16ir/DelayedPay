package com.DelayedPay.DelayedPay.fraud.infrastructure;

import com.DelayedPay.DelayedPay.fraud.config.VelocityConfig;
import com.DelayedPay.DelayedPay.fraud.domain.VelocityConfigProvider;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcVelocityConfigProvider implements VelocityConfigProvider {

  private final JdbcTemplate jdbcTemplate;

  public JdbcVelocityConfigProvider(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public VelocityConfig current() {
    List<VelocityConfig> rows =
        jdbcTemplate.query(
            "SELECT max_attempts, window_seconds, block_minutes FROM velocity_configs"
                + " ORDER BY updated_at DESC LIMIT 1",
            (rs, rowNum) ->
                new VelocityConfig(
                    rs.getInt("max_attempts"),
                    rs.getInt("window_seconds"),
                    rs.getInt("block_minutes")));
    if (rows.isEmpty()) {
      throw new IllegalStateException("No velocity configuration found");
    }
    return rows.get(0);
  }
}
