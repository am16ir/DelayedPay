package com.DelayedPay.DelayedPay.fraud.application;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.fraud.config.VelocityConfig;
import com.DelayedPay.DelayedPay.fraud.domain.VelocityConfigProvider;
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
public class VelocityConfigAdminService {

  private static final String COMPONENT = "VelocityConfigAdminService";

  private final VelocityConfigProvider provider;
  private final JdbcTemplate jdbcTemplate;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public VelocityConfigAdminService(
      VelocityConfigProvider provider,
      JdbcTemplate jdbcTemplate,
      AuditLogger auditLogger,
      Clock clock) {
    this.provider = provider;
    this.jdbcTemplate = jdbcTemplate;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  public VelocityConfig current() {
    return provider.current();
  }

  @Transactional
  public VelocityConfig update(UUID adminId, VelocityConfig request) {
    Objects.requireNonNull(adminId, "adminId must not be null");
    VelocityConfig updated = validate(request);
    VelocityConfig previous = provider.current();
    UUID configId = currentConfigId();

    jdbcTemplate.update(
        "UPDATE velocity_configs SET max_attempts = ?, window_seconds = ?, block_minutes = ?,"
            + " updated_at = ? WHERE velocity_config_id = ?",
        updated.maxAttempts(),
        updated.windowSeconds(),
        updated.blockMinutes(),
        Timestamp.from(Instant.now(clock)),
        configId);

    auditLogger.record(
        adminId.toString(),
        COMPONENT,
        "VELOCITY_CONFIG",
        configId.toString(),
        "VELOCITY_CONFIG_UPDATED",
        "old=" + previous + "; new=" + updated);
    return updated;
  }

  private UUID currentConfigId() {
    List<UUID> ids =
        jdbcTemplate.query(
            "SELECT velocity_config_id FROM velocity_configs ORDER BY updated_at DESC LIMIT 1",
            (rs, rowNum) -> rs.getObject("velocity_config_id", UUID.class));
    if (ids.isEmpty() || ids.get(0) == null) {
      throw new IllegalStateException("No velocity configuration found in velocity_configs");
    }
    return ids.get(0);
  }

  private static VelocityConfig validate(VelocityConfig config) {
    if (config == null) {
      throw new IllegalArgumentException("Velocity configuration must not be null");
    }
    if (config.maxAttempts() <= 0) {
      throw new IllegalArgumentException("maxAttempts must be greater than zero");
    }
    if (config.windowSeconds() <= 0) {
      throw new IllegalArgumentException("windowSeconds must be greater than zero");
    }
    if (config.blockMinutes() <= 0) {
      throw new IllegalArgumentException("blockMinutes must be greater than zero");
    }
    return config;
  }
}
