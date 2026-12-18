package com.DelayedPay.DelayedPay.fees.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import com.DelayedPay.DelayedPay.audit.repository.AuditLogRepository;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfig;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfigProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class FeeConfigAdminServiceIntegrationTest {

  private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-1111-1111-111111111101");
  private static final UUID FEE_CONFIG_ID = UUID.fromString("55555555-5555-5555-5555-555555555501");

  @Autowired private FeeConfigAdminService service;
  @Autowired private FeeConfigProvider provider;
  @Autowired private AuditLogRepository auditLogRepository;

  @Test
  void updatesFeeConfigurationAtRuntimeAndAuditsBeforeAndAfterValues() {
    FeeConfig previous = service.current();
    FeeConfig request =
        new FeeConfig(
            new BigDecimal("3.25"),
            new BigDecimal("0.02000"),
            new BigDecimal("1.50"),
            new BigDecimal("250.00"),
            new BigDecimal("2.50"),
            new BigDecimal("5.00"),
            "electroco",
            LocalDate.of(2026, 12, 20),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("0.50"));

    FeeConfig updated = service.update(ADMIN_ID, request);

    assertEquals(request.fixedFee(), updated.fixedFee());
    assertEquals(request.percentageRate(), updated.percentageRate());
    assertEquals(request.commissionRate(), updated.commissionRate());
    assertEquals("ELECTROCO", updated.promoBillerCode());
    assertEquals(LocalDate.of(2026, 12, 20), updated.promoStart());
    assertEquals(LocalDate.of(2026, 12, 31), updated.promoEnd());
    assertEquals(updated, provider.current());

    List<AuditRecord> logs =
        auditLogRepository.findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
            "FEE_CONFIG", FEE_CONFIG_ID.toString());
    assertFalse(logs.isEmpty());
    AuditRecord latest = logs.get(0);
    assertEquals(ADMIN_ID.toString(), latest.getActorId());
    assertEquals("FeeConfigAdminService", latest.getActorComponent());
    assertEquals("FEE_CONFIG_UPDATED", latest.getReasonCode());
    assertTrue(latest.getDetails().contains("old=" + previous));
    assertTrue(latest.getDetails().contains("new=" + updated));
  }

  @Test
  void rejectsInvalidCommissionAndKeepsExistingConfiguration() {
    FeeConfig previous = service.current();
    FeeConfig invalid =
        new FeeConfig(
            previous.fixedFee(),
            previous.percentageRate(),
            previous.minPercentageFee(),
            previous.tierThreshold(),
            previous.lowTierFee(),
            previous.highTierFee(),
            null,
            null,
            null,
            new BigDecimal("1.01"));

    assertThrows(IllegalArgumentException.class, () -> service.update(ADMIN_ID, invalid));
    assertEquals(previous, provider.current());
  }

  @Test
  void rejectsPromoEndingBeforeItStarts() {
    FeeConfig previous = service.current();
    FeeConfig invalid =
        new FeeConfig(
            previous.fixedFee(),
            previous.percentageRate(),
            previous.minPercentageFee(),
            previous.tierThreshold(),
            previous.lowTierFee(),
            previous.highTierFee(),
            "ELECTROCO",
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2026, 12, 1),
            previous.commissionRate());

    assertThrows(IllegalArgumentException.class, () -> service.update(ADMIN_ID, invalid));
    assertEquals(previous, provider.current());
  }

  @Test
  void rejectsPromoForUnknownBiller() {
    FeeConfig previous = service.current();
    FeeConfig invalid =
        new FeeConfig(
            previous.fixedFee(),
            previous.percentageRate(),
            previous.minPercentageFee(),
            previous.tierThreshold(),
            previous.lowTierFee(),
            previous.highTierFee(),
            "NOPE",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            previous.commissionRate());

    assertThrows(IllegalArgumentException.class, () -> service.update(ADMIN_ID, invalid));
    assertEquals(previous, provider.current());
  }

  @Test
  void rejectsPromoDatesWithoutPromoBiller() {
    FeeConfig previous = service.current();
    FeeConfig invalid =
        new FeeConfig(
            previous.fixedFee(),
            previous.percentageRate(),
            previous.minPercentageFee(),
            previous.tierThreshold(),
            previous.lowTierFee(),
            previous.highTierFee(),
            null,
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            previous.commissionRate());

    assertThrows(IllegalArgumentException.class, () -> service.update(ADMIN_ID, invalid));
    assertEquals(previous, provider.current());
  }
}
