package com.DelayedPay.DelayedPay.reconciliation.service;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.reconciliation.domain.DiscrepancyType;
import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationDiscrepancy;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ReconciliationService {

  private final PayLinkPaymentLookup paymentLookup;
  private final UnknownPaymentResolver unknownPaymentResolver;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public ReconciliationService(
      PayLinkPaymentLookup paymentLookup,
      UnknownPaymentResolver unknownPaymentResolver,
      AuditLogger auditLogger,
      Clock clock) {
    this.paymentLookup = paymentLookup;
    this.unknownPaymentResolver = unknownPaymentResolver;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  public ReconciliationReport reconcile(
      String billerCode, LocalDate settlementDate, List<SettlementRecord> settlementRecords) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("Biller code must not be blank");
    }
    if (settlementDate == null) {
      throw new IllegalArgumentException("Settlement date must not be null");
    }
    if (settlementRecords == null) {
      throw new IllegalArgumentException("Settlement records must not be null");
    }

    String normalizedBillerCode = billerCode.trim().toUpperCase(Locale.ROOT);
    Map<String, SettlementRecord> settlementByRef = indexSettlementRecords(settlementRecords);
    List<PayLinkPaymentRecord> payLinkRecords =
        paymentLookup.findPaymentsForDate(normalizedBillerCode, settlementDate);

    int matchedCount = 0;
    int resolvedCompletedCount = 0;
    int resolvedFailedCount = 0;
    List<ReconciliationDiscrepancy> discrepancies = new ArrayList<>();
    Set<String> seenSettlementRefs = new HashSet<>();

    for (PayLinkPaymentRecord payLink : payLinkRecords) {
      SettlementRecord settlement = settlementByRef.get(payLink.paymentReference());

      if (settlement == null) {
        if (payLink.state() == PaymentState.COMPLETED) {
          discrepancies.add(
              new ReconciliationDiscrepancy(
                  payLink.paymentReference(),
                  DiscrepancyType.MISSING_IN_SETTLEMENT,
                  payLink.state(),
                  payLink.amount(),
                  null,
                  null));
        } else if (payLink.state() == PaymentState.UNKNOWN) {
          unknownPaymentResolver.failFromSettlement(
              payLink.paymentReference(), "Missing from settlement file for " + settlementDate);
          resolvedFailedCount++;
        }
        continue;
      }

      seenSettlementRefs.add(payLink.paymentReference());
      boolean isSettled = "SETTLED".equalsIgnoreCase(settlement.status());
      boolean isFailedAtBiller = "FAILED".equalsIgnoreCase(settlement.status());

      if (payLink.state() == PaymentState.COMPLETED) {
        if (isSettled) {
          if (amountsMatch(payLink.amount(), settlement.amount())) {
            matchedCount++;
          } else {
            discrepancies.add(
                new ReconciliationDiscrepancy(
                    payLink.paymentReference(),
                    DiscrepancyType.AMOUNT_MISMATCH,
                    payLink.state(),
                    payLink.amount(),
                    settlement.amount(),
                    settlement.billerReference()));
          }
        }
      } else if (payLink.state() == PaymentState.UNKNOWN) {
        if (isSettled) {
          if (amountsMatch(payLink.amount(), settlement.amount())) {
            unknownPaymentResolver.confirmFromSettlement(
                payLink.paymentReference(), settlement.billerReference());
            resolvedCompletedCount++;
          } else {
            discrepancies.add(
                new ReconciliationDiscrepancy(
                    payLink.paymentReference(),
                    DiscrepancyType.AMOUNT_MISMATCH,
                    payLink.state(),
                    payLink.amount(),
                    settlement.amount(),
                    settlement.billerReference()));
          }
        } else if (isFailedAtBiller) {
          unknownPaymentResolver.failFromSettlement(
              payLink.paymentReference(), "Marked FAILED in settlement file for " + settlementDate);
          resolvedFailedCount++;
        }
      } else if (isFailedOrRefunded(payLink.state()) && isSettled) {
        discrepancies.add(
            new ReconciliationDiscrepancy(
                payLink.paymentReference(),
                DiscrepancyType.SETTLED_AT_BILLER_FAILED_AT_PAYLINK,
                payLink.state(),
                payLink.amount(),
                settlement.amount(),
                settlement.billerReference()));
      }
    }

    for (SettlementRecord settlement : settlementByRef.values()) {
      if (!seenSettlementRefs.contains(settlement.paymentReference())
          && "SETTLED".equalsIgnoreCase(settlement.status())) {
        discrepancies.add(
            new ReconciliationDiscrepancy(
                settlement.paymentReference(),
                DiscrepancyType.MISSING_IN_PAYLINK,
                null,
                null,
                settlement.amount(),
                settlement.billerReference()));
      }
    }

    auditLogger.record(
        "SYSTEM",
        "RECONCILIATION",
        "RECONCILIATION_RUN",
        normalizedBillerCode + ":" + settlementDate,
        null,
        null,
        "RECONCILIATION_COMPLETED",
        "totalPayLink="
            + payLinkRecords.size()
            + ",totalSettlement="
            + settlementRecords.size()
            + ",matched="
            + matchedCount
            + ",resolvedCompleted="
            + resolvedCompletedCount
            + ",resolvedFailed="
            + resolvedFailedCount
            + ",discrepancies="
            + discrepancies.size());

    return new ReconciliationReport(
        normalizedBillerCode,
        settlementDate,
        payLinkRecords.size(),
        settlementRecords.size(),
        matchedCount,
        resolvedCompletedCount,
        resolvedFailedCount,
        List.copyOf(discrepancies),
        clock.instant());
  }

  private Map<String, SettlementRecord> indexSettlementRecords(
      List<SettlementRecord> settlementRecords) {
    Map<String, SettlementRecord> indexed = new LinkedHashMap<>();
    for (SettlementRecord record : settlementRecords) {
      if (record == null
          || record.paymentReference() == null
          || record.paymentReference().isBlank()) {
        throw new IllegalArgumentException("Settlement record paymentReference must not be blank");
      }
      String ref = record.paymentReference().trim();
      if (indexed.put(ref, record) != null) {
        throw new IllegalArgumentException("Duplicate paymentReference in settlement list: " + ref);
      }
    }
    return indexed;
  }

  private boolean amountsMatch(BigDecimal payLinkAmount, BigDecimal settlementAmount) {
    return payLinkAmount != null
        && settlementAmount != null
        && payLinkAmount.compareTo(settlementAmount) == 0;
  }

  private boolean isFailedOrRefunded(PaymentState state) {
    return state == PaymentState.FAILED || (state != null && "REFUNDED".equals(state.name()));
  }
}
