package com.DelayedPay.DelayedPay.fraud.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import com.DelayedPay.DelayedPay.audit.repository.AuditLogRepository;
import com.DelayedPay.DelayedPay.fraud.config.VelocityConfig;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfig;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfigProvider;
import com.DelayedPay.DelayedPay.fraud.domain.VelocityConfigProvider;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class FraudConfigAdminServiceIntegrationTest {

  private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-1111-1111-111111111101");
  private static final UUID LIMIT_CONFIG_ID =
      UUID.fromString("66666666-6666-6666-6666-666666666601");
  private static final UUID VELOCITY_CONFIG_ID =
      UUID.fromString("77777777-7777-7777-7777-777777777701");

  @Autowired private LimitConfigAdminService limitService;
  @Autowired private VelocityConfigAdminService velocityService;
  @Autowired private LimitConfigProvider limitProvider;
  @Autowired private VelocityConfigProvider velocityProvider;
  @Autowired private AuditLogRepository auditLogRepository;

  @Test
  void updatesLimitConfigurationAtRuntimeAndAuditsBeforeAndAfterValues() {
    LimitConfig previous = limitService.current();
    LimitConfig request =
        new LimitConfig(
            new BigDecimal("10.00"),
            new BigDecimal("20000.00"),
            new BigDecimal("7000.00"),
            new BigDecimal("40000.00"),
            new BigDecimal("45000.00"));

    LimitConfig updated = limitService.update(ADMIN_ID, request);

    assertEquals(request, updated);
    assertEquals(updated, limitProvider.current());

    List<AuditRecord> logs =
        auditLogRepository.findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
            "LIMIT_CONFIG", LIMIT_CONFIG_ID.toString());
    assertFalse(logs.isEmpty());
    AuditRecord latest = logs.get(0);
    assertEquals(ADMIN_ID.toString(), latest.getActorId());
    assertEquals("LimitConfigAdminService", latest.getActorComponent());
    assertEquals("LIMIT_CONFIG_UPDATED", latest.getReasonCode());
    assertEquals("old=" + previous + "; new=" + updated, latest.getDetails());
  }

  @Test
  void rejectsLimitRangeInversionsAndKeepsExistingConfiguration() {
    LimitConfig previous = limitService.current();
    LimitConfig minAboveMax =
        new LimitConfig(
            new BigDecimal("500.00"),
            new BigDecimal("100.00"),
            previous.basicDailyLimit(),
            previous.verifiedDailyLimit(),
            previous.terminalDailyLimit());

    assertThrows(IllegalArgumentException.class, () -> limitService.update(ADMIN_ID, minAboveMax));
    assertEquals(previous, limitProvider.current());

    LimitConfig verifiedBelowBasic =
        new LimitConfig(
            previous.minSinglePayment(),
            previous.maxSinglePayment(),
            new BigDecimal("10000.00"),
            new BigDecimal("5000.00"),
            previous.terminalDailyLimit());

    assertThrows(
        IllegalArgumentException.class, () -> limitService.update(ADMIN_ID, verifiedBelowBasic));
    assertEquals(previous, limitProvider.current());
  }

  @Test
  void rejectsNegativeLimitValues() {
    LimitConfig previous = limitService.current();
    LimitConfig negative =
        new LimitConfig(
            new BigDecimal("-1.00"),
            previous.maxSinglePayment(),
            previous.basicDailyLimit(),
            previous.verifiedDailyLimit(),
            previous.terminalDailyLimit());

    assertThrows(IllegalArgumentException.class, () -> limitService.update(ADMIN_ID, negative));
    assertEquals(previous, limitProvider.current());
  }

  @Test
  void updatesVelocityConfigurationAtRuntimeAndAuditsBeforeAndAfterValues() {
    VelocityConfig previous = velocityService.current();
    VelocityConfig request = new VelocityConfig(8, 120, 20);

    VelocityConfig updated = velocityService.update(ADMIN_ID, request);

    assertEquals(request, updated);
    assertEquals(updated, velocityProvider.current());

    List<AuditRecord> logs =
        auditLogRepository.findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
            "VELOCITY_CONFIG", VELOCITY_CONFIG_ID.toString());
    assertFalse(logs.isEmpty());
    AuditRecord latest = logs.get(0);
    assertEquals(ADMIN_ID.toString(), latest.getActorId());
    assertEquals("VelocityConfigAdminService", latest.getActorComponent());
    assertEquals("VELOCITY_CONFIG_UPDATED", latest.getReasonCode());
    assertEquals("old=" + previous + "; new=" + updated, latest.getDetails());
  }

  @Test
  void rejectsNonPositiveVelocityValuesAndKeepsExistingConfiguration() {
    VelocityConfig previous = velocityService.current();

    assertThrows(
        IllegalArgumentException.class,
        () -> velocityService.update(ADMIN_ID, new VelocityConfig(0, 60, 10)));
    assertThrows(
        IllegalArgumentException.class,
        () -> velocityService.update(ADMIN_ID, new VelocityConfig(5, -1, 10)));
    assertThrows(
        IllegalArgumentException.class,
        () -> velocityService.update(ADMIN_ID, new VelocityConfig(5, 60, 0)));
    assertEquals(previous, velocityProvider.current());
  }
}
