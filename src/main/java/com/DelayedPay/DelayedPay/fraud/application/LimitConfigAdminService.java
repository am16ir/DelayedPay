package com.DelayedPay.DelayedPay.fraud.application;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfig;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfigProvider;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LimitConfigAdminService {

  private static final String COMPONENT = "LimitConfigAdminService";

  private final LimitConfigProvider provider;
  private final JdbcTemplate jdbcTemplate;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public LimitConfigAdminService(
      LimitConfigProvider provider,
      JdbcTemplate jdbcTemplate,
      AuditLogger auditLogger,
      Clock clock) {
    this.provider = provider;
    this.jdbcTemplate = jdbcTemplate;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  public LimitConfig current() {
    return provider.current();
  }

  @Transactional
  public LimitConfig update(UUID adminId, LimitConfig request) {
    Objects.requireNonNull(adminId, "adminId must not be null");
    LimitConfig updated = validate(request);
    LimitConfig previous = provider.current();
    UUID configId = currentConfigId();

    jdbcTemplate.update(
        "UPDATE limit_configs SET min_single_payment = ?, max_single_payment = ?,"
            + " basic_daily_limit = ?, verified_daily_limit = ?, terminal_daily_limit = ?,"
            + " updated_at = ? WHERE limit_config_id = ?",
        updated.minSinglePayment(),
        updated.maxSinglePayment(),
        updated.basicDailyLimit(),
        updated.verifiedDailyLimit(),
        updated.terminalDailyLimit(),
        Timestamp.from(Instant.now(clock)),
        configId);

    auditLogger.record(
        adminId.toString(),
        COMPONENT,
        "LIMIT_CONFIG",
        configId.toString(),
        "LIMIT_CONFIG_UPDATED",
        "old=" + previous + "; new=" + updated);
    return updated;
  }

  private UUID currentConfigId() {
    List<UUID> ids =
        jdbcTemplate.query(
            "SELECT limit_config_id FROM limit_configs ORDER BY updated_at DESC LIMIT 1",
            (rs, rowNum) -> rs.getObject("limit_config_id", UUID.class));
    if (ids.isEmpty() || ids.get(0) == null) {
      throw new IllegalStateException("No limit configuration found in limit_configs");
    }
    return ids.get(0);
  }

  private static LimitConfig validate(LimitConfig config) {
    if (config == null) {
      throw new IllegalArgumentException("Limit configuration must not be null");
    }
    requireField(config.minSinglePayment(), "minSinglePayment");
    requireField(config.maxSinglePayment(), "maxSinglePayment");
    requireField(config.basicDailyLimit(), "basicDailyLimit");
    requireField(config.verifiedDailyLimit(), "verifiedDailyLimit");
    requireField(config.terminalDailyLimit(), "terminalDailyLimit");

    requireNonNegative(config.minSinglePayment(), "minSinglePayment");
    requireNonNegative(config.maxSinglePayment(), "maxSinglePayment");
    requireNonNegative(config.basicDailyLimit(), "basicDailyLimit");
    requireNonNegative(config.verifiedDailyLimit(), "verifiedDailyLimit");
    requireNonNegative(config.terminalDailyLimit(), "terminalDailyLimit");

    if (config.maxSinglePayment().compareTo(config.minSinglePayment()) < 0) {
      throw new IllegalArgumentException(
          "maxSinglePayment must be greater than or equal to minSinglePayment");
    }
    if (config.verifiedDailyLimit().compareTo(config.basicDailyLimit()) < 0) {
      throw new IllegalArgumentException(
          "verifiedDailyLimit must be greater than or equal to basicDailyLimit");
    }
    return config;
  }

  private static void requireField(Object value, String name) {
    if (value == null) {
      throw new IllegalArgumentException(name + " must not be null");
    }
  }

  private static void requireNonNegative(BigDecimal value, String name) {
    if (value.signum() < 0) {
      throw new IllegalArgumentException(name + " must not be negative");
    }
  }
}
