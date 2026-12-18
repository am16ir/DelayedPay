package com.DelayedPay.DelayedPay.fees.application;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfig;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfigProvider;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeeConfigAdminService {

  private static final String COMPONENT = "FeeConfigAdminService";

  private final FeeConfigProvider provider;
  private final JdbcTemplate jdbcTemplate;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public FeeConfigAdminService(
      FeeConfigProvider provider, JdbcTemplate jdbcTemplate, AuditLogger auditLogger, Clock clock) {
    this.provider = provider;
    this.jdbcTemplate = jdbcTemplate;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  public FeeConfig current() {
    return provider.current();
  }

  @Transactional
  public FeeConfig update(UUID adminId, FeeConfig request) {
    Objects.requireNonNull(adminId, "adminId must not be null");
    FeeConfig updated = validate(request);
    FeeConfig previous = provider.current();
    UUID configId = currentConfigId();

    jdbcTemplate.update(
        "UPDATE fee_configs SET fixed_fee = ?, percentage_rate = ?, min_percentage_fee = ?,"
            + " tier_threshold = ?, low_tier_fee = ?, high_tier_fee = ?, promo_biller_code = ?,"
            + " promo_start = ?, promo_end = ?, commission_rate = ?, updated_at = ?"
            + " WHERE fee_config_id = ?",
        updated.fixedFee(),
        updated.percentageRate(),
        updated.minPercentageFee(),
        updated.tierThreshold(),
        updated.lowTierFee(),
        updated.highTierFee(),
        updated.promoBillerCode(),
        updated.promoStart() == null ? null : Date.valueOf(updated.promoStart()),
        updated.promoEnd() == null ? null : Date.valueOf(updated.promoEnd()),
        updated.commissionRate(),
        Timestamp.from(Instant.now(clock)),
        configId);

    auditLogger.record(
        adminId.toString(),
        COMPONENT,
        "FEE_CONFIG",
        configId.toString(),
        "FEE_CONFIG_UPDATED",
        "old=" + previous + "; new=" + updated);
    return updated;
  }

  private UUID currentConfigId() {
    List<UUID> ids =
        jdbcTemplate.query(
            "SELECT fee_config_id FROM fee_configs ORDER BY updated_at DESC LIMIT 1",
            (rs, rowNum) -> rs.getObject("fee_config_id", UUID.class));
    if (ids.isEmpty() || ids.get(0) == null) {
      throw new IllegalStateException("No fee configuration found in fee_configs");
    }
    return ids.get(0);
  }

  private FeeConfig validate(FeeConfig config) {
    if (config == null) {
      throw new IllegalArgumentException("Fee configuration must not be null");
    }
    requireField(config.fixedFee(), "fixedFee");
    requireField(config.percentageRate(), "percentageRate");
    requireField(config.minPercentageFee(), "minPercentageFee");
    requireField(config.tierThreshold(), "tierThreshold");
    requireField(config.lowTierFee(), "lowTierFee");
    requireField(config.highTierFee(), "highTierFee");
    requireField(config.commissionRate(), "commissionRate");

    requireNonNegative(config.fixedFee(), "fixedFee");
    requireNonNegative(config.percentageRate(), "percentageRate");
    requireNonNegative(config.minPercentageFee(), "minPercentageFee");
    requireNonNegative(config.tierThreshold(), "tierThreshold");
    requireNonNegative(config.lowTierFee(), "lowTierFee");
    requireNonNegative(config.highTierFee(), "highTierFee");
    requireNonNegative(config.commissionRate(), "commissionRate");
    if (config.commissionRate().compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException("commissionRate must be between 0 and 1");
    }
    if (config.percentageRate().compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException(
          "percentageRate must be a fraction between 0 and 1 (0.015 means 1.5%)");
    }
    requireMaxTwoDecimals(config.fixedFee(), "fixedFee");
    requireMaxTwoDecimals(config.minPercentageFee(), "minPercentageFee");
    requireMaxTwoDecimals(config.tierThreshold(), "tierThreshold");
    requireMaxTwoDecimals(config.lowTierFee(), "lowTierFee");
    requireMaxTwoDecimals(config.highTierFee(), "highTierFee");

    String promoBillerCode = normalizePromoCode(config.promoBillerCode());
    LocalDate promoStart = config.promoStart();
    LocalDate promoEnd = config.promoEnd();
    if (promoBillerCode == null) {
      if (promoStart != null || promoEnd != null) {
        throw new IllegalArgumentException("promoStart and promoEnd require promoBillerCode");
      }
    } else {
      if (promoStart == null || promoEnd == null) {
        throw new IllegalArgumentException(
            "promoStart and promoEnd are required when promoBillerCode is set");
      }
      if (promoEnd.isBefore(promoStart)) {
        throw new IllegalArgumentException("promoEnd must not be before promoStart");
      }
      Integer billerCount =
          jdbcTemplate.queryForObject(
              "SELECT COUNT(*) FROM billers WHERE code = ?", Integer.class, promoBillerCode);
      if (billerCount == null || billerCount == 0) {
        throw new IllegalArgumentException("Unknown promo biller: " + promoBillerCode);
      }
    }

    return new FeeConfig(
        config.fixedFee(),
        config.percentageRate(),
        config.minPercentageFee(),
        config.tierThreshold(),
        config.lowTierFee(),
        config.highTierFee(),
        promoBillerCode,
        promoStart,
        promoEnd,
        config.commissionRate());
  }

  private static void requireMaxTwoDecimals(BigDecimal value, String name) {
    if (value.stripTrailingZeros().scale() > 2) {
      throw new IllegalArgumentException(name + " must have at most 2 decimal places");
    }
  }

  private static String normalizePromoCode(String code) {
    if (code == null) {
      return null;
    }
    String trimmed = code.trim();
    return trimmed.isEmpty() ? null : trimmed.toUpperCase(Locale.ROOT);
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
