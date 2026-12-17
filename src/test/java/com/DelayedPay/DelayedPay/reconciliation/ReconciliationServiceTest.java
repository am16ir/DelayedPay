package com.DelayedPay.DelayedPay.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.reconciliation.domain.DiscrepancyType;
import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationDiscrepancy;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import com.DelayedPay.DelayedPay.reconciliation.service.PayLinkPaymentLookup;
import com.DelayedPay.DelayedPay.reconciliation.service.ReconciliationService;
import com.DelayedPay.DelayedPay.reconciliation.service.UnknownPaymentResolver;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReconciliationServiceTest {

  private static final String BILLER_CODE = "ELECTROCO";
  private static final LocalDate SETTLEMENT_DATE = LocalDate.of(2026, 12, 16);
  private static final Instant NOW = Instant.parse("2026-12-17T01:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("Africa/Cairo"));

  private StubPaymentLookup paymentLookup;
  private RecordingUnknownPaymentResolver unknownResolver;
  private RecordingAuditLogger auditLogger;
  private ReconciliationService service;

  @BeforeEach
  void setUp() {
    paymentLookup = new StubPaymentLookup();
    unknownResolver = new RecordingUnknownPaymentResolver();
    auditLogger = new RecordingAuditLogger();
    service = new ReconciliationService(paymentLookup, unknownResolver, auditLogger, CLOCK);
  }

  @Test
  void matchesCompletedPayLinkPaymentsWithSettlementRecords() {
    paymentLookup.add(
        new PayLinkPaymentRecord(
            "PAY-2026-0001", BILLER_CODE, PaymentState.COMPLETED, new BigDecimal("350.00")),
        new PayLinkPaymentRecord(
            "PAY-2026-0002", BILLER_CODE, PaymentState.COMPLETED, new BigDecimal("120.50")));

    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord("PAY-2026-0001", "ELC-101", new BigDecimal("350.00"), "SETTLED"),
            new SettlementRecord("PAY-2026-0002", "ELC-102", new BigDecimal("120.50"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER_CODE, SETTLEMENT_DATE, settlement);

    assertThat(report.billerCode()).isEqualTo(BILLER_CODE);
    assertThat(report.settlementDate()).isEqualTo(SETTLEMENT_DATE);
    assertThat(report.totalPayLinkRecords()).isEqualTo(2);
    assertThat(report.totalSettlementRecords()).isEqualTo(2);
    assertThat(report.matchedCount()).isEqualTo(2);
    assertThat(report.resolvedCompletedCount()).isZero();
    assertThat(report.resolvedFailedCount()).isZero();
    assertThat(report.discrepancies()).isEmpty();
    assertThat(report.generatedAt()).isEqualTo(NOW);
    assertThat(unknownResolver.confirmedReferences()).isEmpty();
    assertThat(unknownResolver.failedReferences()).isEmpty();
  }

  @Test
  void hardCase7FlagsSettlementRecordForFailedPayLinkPaymentWithoutAutoMutation() {
    paymentLookup.add(
        new PayLinkPaymentRecord(
            "PAY-2026-0007", BILLER_CODE, PaymentState.FAILED, new BigDecimal("350.00")));

    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord("PAY-2026-0007", "ELC-777", new BigDecimal("350.00"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER_CODE, SETTLEMENT_DATE, settlement);

    assertThat(report.matchedCount()).isZero();
    assertThat(report.discrepancies()).hasSize(1);

    ReconciliationDiscrepancy discrepancy = report.discrepancies().get(0);
    assertThat(discrepancy.paymentReference()).isEqualTo("PAY-2026-0007");
    assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.SETTLED_AT_BILLER_FAILED_AT_PAYLINK);
    assertThat(discrepancy.payLinkState()).isEqualTo(PaymentState.FAILED);
    assertThat(discrepancy.payLinkAmount()).isEqualByComparingTo("350.00");
    assertThat(discrepancy.settlementAmount()).isEqualByComparingTo("350.00");
    assertThat(discrepancy.billerReference()).isEqualTo("ELC-777");

    // Must NOT automatically confirm, fail, or mutate ledger state
    assertThat(unknownResolver.confirmedReferences()).isEmpty();
    assertThat(unknownResolver.failedReferences()).isEmpty();
  }

  @Test
  void flagsAmountMismatchWhenSettlementAmountDiffersFromPayLink() {
    paymentLookup.add(
        new PayLinkPaymentRecord(
            "PAY-2026-0010", BILLER_CODE, PaymentState.COMPLETED, new BigDecimal("350.00")));

    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord("PAY-2026-0010", "ELC-010", new BigDecimal("340.00"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER_CODE, SETTLEMENT_DATE, settlement);

    assertThat(report.matchedCount()).isZero();
    assertThat(report.discrepancies()).hasSize(1);
    ReconciliationDiscrepancy discrepancy = report.discrepancies().get(0);
    assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.AMOUNT_MISMATCH);
    assertThat(discrepancy.payLinkAmount()).isEqualByComparingTo("350.00");
    assertThat(discrepancy.settlementAmount()).isEqualByComparingTo("340.00");
    assertThat(unknownResolver.confirmedReferences()).isEmpty();
    assertThat(unknownResolver.failedReferences()).isEmpty();
  }

  @Test
  void flagsCompletedPayLinkPaymentMissingFromSettlementFile() {
    paymentLookup.add(
        new PayLinkPaymentRecord(
            "PAY-2026-0011", BILLER_CODE, PaymentState.COMPLETED, new BigDecimal("200.00")));

    ReconciliationReport report = service.reconcile(BILLER_CODE, SETTLEMENT_DATE, List.of());

    assertThat(report.matchedCount()).isZero();
    assertThat(report.discrepancies()).hasSize(1);
    ReconciliationDiscrepancy discrepancy = report.discrepancies().get(0);
    assertThat(discrepancy.paymentReference()).isEqualTo("PAY-2026-0011");
    assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.MISSING_IN_SETTLEMENT);
    assertThat(discrepancy.payLinkState()).isEqualTo(PaymentState.COMPLETED);
    assertThat(discrepancy.settlementAmount()).isNull();
  }

  @Test
  void flagsSettlementRecordMissingFromPayLinkRecords() {
    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord("PAY-2026-9999", "ELC-999", new BigDecimal("95.00"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER_CODE, SETTLEMENT_DATE, settlement);

    assertThat(report.matchedCount()).isZero();
    assertThat(report.discrepancies()).hasSize(1);
    ReconciliationDiscrepancy discrepancy = report.discrepancies().get(0);
    assertThat(discrepancy.paymentReference()).isEqualTo("PAY-2026-9999");
    assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.MISSING_IN_PAYLINK);
    assertThat(discrepancy.payLinkState()).isNull();
    assertThat(discrepancy.settlementAmount()).isEqualByComparingTo("95.00");
  }

  @Test
  void resolvesUnknownPaymentToCompletedWhenPresentInSettlementWithMatchingAmount() {
    paymentLookup.add(
        new PayLinkPaymentRecord(
            "PAY-2026-0020", BILLER_CODE, PaymentState.UNKNOWN, new BigDecimal("500.00")));

    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord("PAY-2026-0020", "ELC-020", new BigDecimal("500.00"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER_CODE, SETTLEMENT_DATE, settlement);

    assertThat(report.resolvedCompletedCount()).isEqualTo(1);
    assertThat(report.resolvedFailedCount()).isZero();
    assertThat(report.discrepancies()).isEmpty();
    assertThat(unknownResolver.confirmedReferences()).containsExactly("PAY-2026-0020");
    assertThat(unknownResolver.failedReferences()).isEmpty();
  }

  @Test
  void resolvesUnknownPaymentToFailedWhenAbsentFromSettlementFile() {
    paymentLookup.add(
        new PayLinkPaymentRecord(
            "PAY-2026-0021", BILLER_CODE, PaymentState.UNKNOWN, new BigDecimal("500.00")));

    ReconciliationReport report = service.reconcile(BILLER_CODE, SETTLEMENT_DATE, List.of());

    assertThat(report.resolvedCompletedCount()).isZero();
    assertThat(report.resolvedFailedCount()).isEqualTo(1);
    assertThat(report.discrepancies()).isEmpty();
    assertThat(unknownResolver.confirmedReferences()).isEmpty();
    assertThat(unknownResolver.failedReferences()).containsExactly("PAY-2026-0021");
  }

  @Test
  void recordsAuditEntryForReconciliationRun() {
    paymentLookup.add(
        new PayLinkPaymentRecord(
            "PAY-2026-0001", BILLER_CODE, PaymentState.COMPLETED, new BigDecimal("100.00")));
    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord("PAY-2026-0001", "ELC-001", new BigDecimal("100.00"), "SETTLED"));

    service.reconcile(BILLER_CODE, SETTLEMENT_DATE, settlement);

    assertThat(auditLogger.recordedComponents()).containsExactly("RECONCILIATION");
    assertThat(auditLogger.recordedReasonCodes()).containsExactly("RECONCILIATION_COMPLETED");
  }

  @Test
  void rejectsBlankBillerCodeOrNullDate() {
    assertThatThrownBy(() -> service.reconcile(" ", SETTLEMENT_DATE, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.reconcile(BILLER_CODE, null, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.reconcile(BILLER_CODE, SETTLEMENT_DATE, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
    @Test
    void resolvesUnknownPaymentToFailedWhenMarkedFailedInSettlementFile() {
        paymentLookup.add(
                new PayLinkPaymentRecord(
                        "PAY-2026-0023", BILLER_CODE, PaymentState.UNKNOWN, new BigDecimal("500.00")));
        List<SettlementRecord> settlement
                = List.of(
                        new SettlementRecord("PAY-2026-0023", "ELC-023", new BigDecimal("500.00"), "FAILED"));

        ReconciliationReport report = service.reconcile(BILLER_CODE, SETTLEMENT_DATE, settlement);

        assertThat(report.matchedCount()).isZero();
        assertThat(report.resolvedCompletedCount()).isZero();
        assertThat(report.resolvedFailedCount()).isEqualTo(1);
        assertThat(report.discrepancies()).isEmpty();
        assertThat(unknownResolver.confirmedReferences()).isEmpty();
        assertThat(unknownResolver.failedReferences()).containsExactly("PAY-2026-0023");
    }

  private static final class StubPaymentLookup implements PayLinkPaymentLookup {
    private final List<PayLinkPaymentRecord> records = new ArrayList<>();

    void add(PayLinkPaymentRecord... items) {
      records.addAll(List.of(items));
    }

    @Override
    public List<PayLinkPaymentRecord> findPaymentsForDate(String billerCode, LocalDate date) {
      return records.stream().filter(r -> r.billerCode().equalsIgnoreCase(billerCode)).toList();
    }
  }

  private static final class RecordingUnknownPaymentResolver implements UnknownPaymentResolver {
    private final List<String> confirmed = new ArrayList<>();
    private final List<String> failed = new ArrayList<>();

    @Override
    public void confirmFromSettlement(String paymentReference, String billerReference) {
      confirmed.add(paymentReference);
    }

    @Override
    public void failFromSettlement(String paymentReference, String reason) {
      failed.add(paymentReference);
    }

    List<String> confirmedReferences() {
      return confirmed;
    }

    List<String> failedReferences() {
      return failed;
    }
  }

  private static final class RecordingAuditLogger implements AuditLogger {
    private final List<String> components = new ArrayList<>();
    private final List<String> reasonCodes = new ArrayList<>();

    @Override
    public AuditRecord record(
        String actorId,
        String actorComponent,
        String targetEntityType,
        String targetEntityId,
        UUID ledgerEntryId,
        UUID paymentHoldId,
        String reasonCode,
        String details) {
      components.add(actorComponent);
      reasonCodes.add(reasonCode);
      return null;
    }

    List<String> recordedComponents() {
      return components;
    }

    List<String> recordedReasonCodes() {
      return reasonCodes;
    }
  }
}
