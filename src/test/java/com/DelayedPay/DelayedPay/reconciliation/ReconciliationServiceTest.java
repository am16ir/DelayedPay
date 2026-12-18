package com.DelayedPay.DelayedPay.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.reconciliation.service.PayLinkPaymentLookup;
import com.DelayedPay.DelayedPay.reconciliation.service.ReconciliationService;
import com.DelayedPay.DelayedPay.reconciliation.service.UnknownPaymentResolver;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.reconciliation.domain.DiscrepancyType;
import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationDiscrepancy;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReconciliationServiceTest {

  private static final String BILLER = "ELECTROCO";
  private static final LocalDate SETTLEMENT_DATE = LocalDate.of(2026, 12, 17);
  private static final Instant FIXED_NOW = Instant.parse("2026-12-18T00:05:00Z");

  private PayLinkPaymentLookup paymentLookup;
  private UnknownPaymentResolver unknownPaymentResolver;
  private AuditLogger auditLogger;
  private ReconciliationService service;

  @BeforeEach
  void setUp() {
    paymentLookup = mock(PayLinkPaymentLookup.class);
    unknownPaymentResolver = mock(UnknownPaymentResolver.class);
    auditLogger = mock(AuditLogger.class);
    Clock clock = Clock.fixed(FIXED_NOW, ZoneId.of("Africa/Cairo"));
    service = new ReconciliationService(paymentLookup, unknownPaymentResolver, auditLogger, clock);
  }

  @Test
  void matchedCompletedPayment_normalizesBillerAndWritesNoAuditLog() {
    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "PAY-1", BILLER, PaymentState.COMPLETED, new BigDecimal("150.00"))));

    List<SettlementRecord> settlement =
        List.of(new SettlementRecord("PAY-1", "ELC-1", new BigDecimal("150.0"), " settled "));

    ReconciliationReport report = service.reconcile("  electroco ", SETTLEMENT_DATE, settlement);

    assertEquals(BILLER, report.billerCode());
    assertEquals(SETTLEMENT_DATE, report.settlementDate());
    assertEquals(1, report.totalPayLinkRecords());
    assertEquals(1, report.totalSettlementRecords());
    assertEquals(1, report.matchedCount());
    assertEquals(0, report.resolvedCompletedCount());
    assertEquals(0, report.resolvedFailedCount());
    assertTrue(report.discrepancies().isEmpty());
    assertEquals(FIXED_NOW, report.generatedAt());
    verifyNoInteractions(unknownPaymentResolver, auditLogger);
  }

  @Test
  void unknownPaymentSettledWithMatchingAmount_confirmsWithoutAuditLog() {
    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "PAY-UNK-1", BILLER, PaymentState.UNKNOWN, new BigDecimal("200.00"))));

    List<SettlementRecord> settlement =
        List.of(new SettlementRecord("PAY-UNK-1", "ELC-200", new BigDecimal("200.00"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

    assertEquals(1, report.resolvedCompletedCount());
    assertEquals(0, report.resolvedFailedCount());
    assertTrue(report.discrepancies().isEmpty());
    verify(unknownPaymentResolver).confirmFromSettlement("PAY-UNK-1", "ELC-200");
    verifyNoMoreInteractions(unknownPaymentResolver);
    verifyNoInteractions(auditLogger);
  }

  @Test
  void unknownPaymentSettledWithMismatchedAmount_recordsDiscrepancyAndDoesNotResolve() {
    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "PAY-UNK-2", BILLER, PaymentState.UNKNOWN, new BigDecimal("200.00"))));

    List<SettlementRecord> settlement =
        List.of(new SettlementRecord("PAY-UNK-2", "ELC-2", new BigDecimal("250.00"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

    assertEquals(0, report.resolvedCompletedCount());
    assertEquals(0, report.resolvedFailedCount());
    assertEquals(1, report.discrepancies().size());
    assertEquals(
        new ReconciliationDiscrepancy(
            "PAY-UNK-2",
            DiscrepancyType.AMOUNT_MISMATCH,
            PaymentState.UNKNOWN,
            new BigDecimal("200.00"),
            new BigDecimal("250.00"),
            "ELC-2"),
        report.discrepancies().get(0));
    verifyNoInteractions(unknownPaymentResolver);
    verify(auditLogger)
        .record(
            eq("SYSTEM"),
            eq("RECONCILIATION"),
            eq("BILL_PAYMENT"),
            eq("PAY-UNK-2"),
            isNull(),
            isNull(),
            eq("AMOUNT_MISMATCH"),
            eq(
                "biller=ELECTROCO,date=2026-12-17,payLinkState=UNKNOWN,"
                    + "payLinkAmount=200.00,settlementAmount=250.00,billerReference=ELC-2"));
    verifyNoMoreInteractions(auditLogger);
  }

  @Test
  void unknownPaymentFailedOrMissingInSettlement_failsWithoutAuditLog() {
    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "PAY-UNK-FAIL", BILLER, PaymentState.UNKNOWN, new BigDecimal("100.00")),
                new PayLinkPaymentRecord(
                    "PAY-UNK-MISS", BILLER, PaymentState.UNKNOWN, new BigDecimal("75.00"))));

    List<SettlementRecord> settlement =
        List.of(new SettlementRecord("PAY-UNK-FAIL", "ELC-F", new BigDecimal("100.00"), "FAILED"));

    ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

    assertEquals(0, report.resolvedCompletedCount());
    assertEquals(2, report.resolvedFailedCount());
    assertTrue(report.discrepancies().isEmpty());
    verify(unknownPaymentResolver)
        .failFromSettlement("PAY-UNK-FAIL", "Marked FAILED in settlement file for 2026-12-17");
    verify(unknownPaymentResolver)
        .failFromSettlement("PAY-UNK-MISS", "Missing from settlement file for 2026-12-17");
    verifyNoMoreInteractions(unknownPaymentResolver);
    verifyNoInteractions(auditLogger);
  }

  @Test
  void settledAtBillerWhenFailedRefundedOrRejectedAtPayLink_recordsDiscrepanciesAndAudits() {
    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "PAY-F", BILLER, PaymentState.FAILED, new BigDecimal("50.00")),
                new PayLinkPaymentRecord(
                    "PAY-R", BILLER, PaymentState.REFUNDED, new BigDecimal("60.00")),
                new PayLinkPaymentRecord(
                    "PAY-J", BILLER, PaymentState.REJECTED, new BigDecimal("70.00"))));

    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord("PAY-F", "ELC-F", new BigDecimal("50.00"), "SETTLED"),
            new SettlementRecord("PAY-R", "ELC-R", new BigDecimal("60.00"), "SETTLED"),
            new SettlementRecord("PAY-J", "ELC-J", new BigDecimal("70.00"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

    assertEquals(3, report.discrepancies().size());
    assertTrue(
        report.discrepancies().stream()
            .allMatch(d -> d.type() == DiscrepancyType.SETTLED_AT_BILLER_FAILED_AT_PAYLINK));
    verifyNoInteractions(unknownPaymentResolver);
    verify(auditLogger)
        .record(
            eq("SYSTEM"),
            eq("RECONCILIATION"),
            eq("BILL_PAYMENT"),
            eq("PAY-F"),
            isNull(),
            isNull(),
            eq("SETTLED_AT_BILLER_FAILED_AT_PAYLINK"),
            eq(
                "biller=ELECTROCO,date=2026-12-17,payLinkState=FAILED,"
                    + "payLinkAmount=50.00,settlementAmount=50.00,billerReference=ELC-F"));
    verify(auditLogger)
        .record(
            eq("SYSTEM"),
            eq("RECONCILIATION"),
            eq("BILL_PAYMENT"),
            eq("PAY-R"),
            isNull(),
            isNull(),
            eq("SETTLED_AT_BILLER_FAILED_AT_PAYLINK"),
            eq(
                "biller=ELECTROCO,date=2026-12-17,payLinkState=REFUNDED,"
                    + "payLinkAmount=60.00,settlementAmount=60.00,billerReference=ELC-R"));
    verify(auditLogger)
        .record(
            eq("SYSTEM"),
            eq("RECONCILIATION"),
            eq("BILL_PAYMENT"),
            eq("PAY-J"),
            isNull(),
            isNull(),
            eq("SETTLED_AT_BILLER_FAILED_AT_PAYLINK"),
            eq(
                "biller=ELECTROCO,date=2026-12-17,payLinkState=REJECTED,"
                    + "payLinkAmount=70.00,settlementAmount=70.00,billerReference=ELC-J"));
    verifyNoMoreInteractions(auditLogger);
  }

  @Test
  void completedPaymentMissingOrFailedAtBiller_recordsDiscrepanciesAndAudits() {
    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "PAY-MISS", BILLER, PaymentState.COMPLETED, new BigDecimal("120.5")),
                new PayLinkPaymentRecord(
                    "PAY-CONFLICT", BILLER, PaymentState.COMPLETED, new BigDecimal("80.00"))));

    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord(
                "PAY-CONFLICT", "ELC-CONFLICT", new BigDecimal("80.00"), "FAILED"));

    ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

    assertEquals(2, report.discrepancies().size());
    assertEquals(DiscrepancyType.MISSING_IN_SETTLEMENT, report.discrepancies().get(0).type());
    assertEquals(
        DiscrepancyType.FAILED_AT_BILLER_COMPLETED_AT_PAYLINK,
        report.discrepancies().get(1).type());
    verifyNoInteractions(unknownPaymentResolver);
    verify(auditLogger)
        .record(
            eq("SYSTEM"),
            eq("RECONCILIATION"),
            eq("BILL_PAYMENT"),
            eq("PAY-MISS"),
            isNull(),
            isNull(),
            eq("MISSING_IN_SETTLEMENT"),
            eq(
                "biller=ELECTROCO,date=2026-12-17,payLinkState=COMPLETED,"
                    + "payLinkAmount=120.50,settlementAmount=null,billerReference=null"));
    verify(auditLogger)
        .record(
            eq("SYSTEM"),
            eq("RECONCILIATION"),
            eq("BILL_PAYMENT"),
            eq("PAY-CONFLICT"),
            isNull(),
            isNull(),
            eq("FAILED_AT_BILLER_COMPLETED_AT_PAYLINK"),
            eq(
                "biller=ELECTROCO,date=2026-12-17,payLinkState=COMPLETED,"
                    + "payLinkAmount=80.00,settlementAmount=80.00,billerReference=ELC-CONFLICT"));
    verifyNoMoreInteractions(auditLogger);
  }

  @Test
  void missingInPayLinkAndUnexpectedState_auditOnlySettledDiscrepancies() {
    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "PAY-SENT", BILLER, PaymentState.SENT_TO_BILLER, new BigDecimal("50.00")),
                new PayLinkPaymentRecord(
                    "PAY-BOTH-FAILED", BILLER, PaymentState.FAILED, new BigDecimal("30.00"))));

    List<SettlementRecord> settlement =
        List.of(
            new SettlementRecord("PAY-SENT", "ELC-SENT", new BigDecimal("50.00"), "SETTLED"),
            new SettlementRecord("PAY-BOTH-FAILED", "ELC-BF", new BigDecimal("30.00"), "FAILED"),
            new SettlementRecord("PAY-EXT-SETTLED", "ELC-99", new BigDecimal("99"), "SETTLED"),
            new SettlementRecord("PAY-EXT-FAILED", "ELC-EXF", new BigDecimal("40.00"), "FAILED"));

    ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

    assertEquals(2, report.discrepancies().size());
    assertEquals(DiscrepancyType.UNEXPECTED_PAYLINK_STATE, report.discrepancies().get(0).type());
    assertEquals(DiscrepancyType.MISSING_IN_PAYLINK, report.discrepancies().get(1).type());
    verifyNoInteractions(unknownPaymentResolver);
    verify(auditLogger)
        .record(
            eq("SYSTEM"),
            eq("RECONCILIATION"),
            eq("BILL_PAYMENT"),
            eq("PAY-SENT"),
            isNull(),
            isNull(),
            eq("UNEXPECTED_PAYLINK_STATE"),
            eq(
                "biller=ELECTROCO,date=2026-12-17,payLinkState=SENT_TO_BILLER,"
                    + "payLinkAmount=50.00,settlementAmount=50.00,billerReference=ELC-SENT"));
    verify(auditLogger)
        .record(
            eq("SYSTEM"),
            eq("RECONCILIATION"),
            eq("BILL_PAYMENT"),
            eq("PAY-EXT-SETTLED"),
            isNull(),
            isNull(),
            eq("MISSING_IN_PAYLINK"),
            eq(
                "biller=ELECTROCO,date=2026-12-17,payLinkState=null,"
                    + "payLinkAmount=null,settlementAmount=99.00,billerReference=ELC-99"));
    verifyNoMoreInteractions(auditLogger);
  }

  @Test
  void referencesWithWhitespace_matchAfterTrimWithoutFalseDiscrepancy() {
    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "  PAY-1  ", BILLER, PaymentState.COMPLETED, new BigDecimal("100.00"))));

    List<SettlementRecord> settlement =
        List.of(new SettlementRecord(" PAY-1 ", "ELC-1", new BigDecimal("100.00"), "SETTLED"));

    ReconciliationReport report = service.reconcile(BILLER, SETTLEMENT_DATE, settlement);

    assertEquals(1, report.matchedCount());
    assertTrue(report.discrepancies().isEmpty());
    verifyNoInteractions(unknownPaymentResolver, auditLogger);
  }

  @Test
  void invalidInputsAndLookupErrors_throwWithoutSideEffects() {
    assertThrows(
        IllegalArgumentException.class, () -> service.reconcile(" ", SETTLEMENT_DATE, List.of()));
    assertThrows(IllegalArgumentException.class, () -> service.reconcile(BILLER, null, List.of()));
    assertThrows(
        IllegalArgumentException.class, () -> service.reconcile(BILLER, SETTLEMENT_DATE, null));

    List<SettlementRecord> duplicateRefs =
        List.of(
            new SettlementRecord("PAY-1", "ELC-1", new BigDecimal("10.00"), "SETTLED"),
            new SettlementRecord(" PAY-1 ", "ELC-2", new BigDecimal("10.00"), "SETTLED"));
    assertThrows(
        IllegalArgumentException.class,
        () -> service.reconcile(BILLER, SETTLEMENT_DATE, duplicateRefs));

    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE)).thenReturn(null);
    assertThrows(
        IllegalStateException.class, () -> service.reconcile(BILLER, SETTLEMENT_DATE, List.of()));

    when(paymentLookup.findPaymentsForDate(BILLER, SETTLEMENT_DATE))
        .thenReturn(
            List.of(
                new PayLinkPaymentRecord(
                    "   ", BILLER, PaymentState.COMPLETED, new BigDecimal("10.00"))));
    assertThrows(
        IllegalStateException.class, () -> service.reconcile(BILLER, SETTLEMENT_DATE, List.of()));

    verifyNoInteractions(unknownPaymentResolver, auditLogger);
  }
}
