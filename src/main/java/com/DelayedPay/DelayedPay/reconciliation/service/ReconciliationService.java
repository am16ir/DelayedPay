package com.DelayedPay.DelayedPay.reconciliation.service;

import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.reconciliation.domain.DiscrepancyType;
import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationDiscrepancy;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import com.DelayedPay.DelayedPay.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentConfirmedEvent;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentFailedEvent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReconciliationService {

  private final PayLinkPaymentLookup paymentLookup;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public ReconciliationService(
      PayLinkPaymentLookup paymentLookup, ApplicationEventPublisher eventPublisher, Clock clock) {
    this.paymentLookup = paymentLookup;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  @Transactional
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
    if (payLinkRecords == null) {
      throw new IllegalStateException("PayLink payment lookup returned null");
    }

    Instant generatedAt = clock.instant();
    int matchedCount = 0;
    int resolvedCompletedCount = 0;
    int resolvedFailedCount = 0;
    List<ReconciliationDiscrepancy> discrepancies = new ArrayList<>();
    List<Object> resolutionEvents = new ArrayList<>();
    Set<String> seenSettlementRefs = new HashSet<>();

    for (PayLinkPaymentRecord payLink : payLinkRecords) {
      if (payLink == null
          || payLink.paymentReference() == null
          || payLink.paymentReference().isBlank()) {
        throw new IllegalStateException(
            "PayLink payment record paymentReference must not be blank");
      }

      String payLinkRef = payLink.paymentReference().trim();
      SettlementRecord settlement = settlementByRef.get(payLinkRef);

      if (settlement == null) {
        if (payLink.state() == PaymentState.COMPLETED) {
          discrepancies.add(
              new ReconciliationDiscrepancy(
                  payLinkRef,
                  DiscrepancyType.MISSING_IN_SETTLEMENT,
                  payLink.state(),
                  payLink.amount(),
                  null,
                  null));
        } else if (payLink.state() == PaymentState.UNKNOWN) {
          resolutionEvents.add(
              new SettlementPaymentFailedEvent(
                  payLinkRef,
                  normalizedBillerCode,
                  "Missing from settlement file for " + settlementDate,
                  settlementDate,
                  generatedAt));
          resolvedFailedCount++;
        }
        continue;
      }

      seenSettlementRefs.add(payLinkRef);
      boolean isSettled = statusMatches(settlement.status(), "SETTLED");
      boolean isFailedAtBiller = statusMatches(settlement.status(), "FAILED");

      if (payLink.state() == PaymentState.COMPLETED) {
        if (isSettled) {
          if (amountsMatch(payLink.amount(), settlement.amount())) {
            matchedCount++;
          } else {
            discrepancies.add(
                new ReconciliationDiscrepancy(
                    payLinkRef,
                    DiscrepancyType.AMOUNT_MISMATCH,
                    payLink.state(),
                    payLink.amount(),
                    settlement.amount(),
                    settlement.billerReference()));
          }
        } else if (isFailedAtBiller) {
          discrepancies.add(
              new ReconciliationDiscrepancy(
                  payLinkRef,
                  DiscrepancyType.FAILED_AT_BILLER_COMPLETED_AT_PAYLINK,
                  payLink.state(),
                  payLink.amount(),
                  settlement.amount(),
                  settlement.billerReference()));
        }
      } else if (payLink.state() == PaymentState.UNKNOWN) {
        if (isSettled) {
          if (amountsMatch(payLink.amount(), settlement.amount())) {
            resolutionEvents.add(
                new SettlementPaymentConfirmedEvent(
                    payLinkRef,
                    normalizedBillerCode,
                    settlement.billerReference(),
                    settlementDate,
                    generatedAt));
            resolvedCompletedCount++;
          } else {
            discrepancies.add(
                new ReconciliationDiscrepancy(
                    payLinkRef,
                    DiscrepancyType.AMOUNT_MISMATCH,
                    payLink.state(),
                    payLink.amount(),
                    settlement.amount(),
                    settlement.billerReference()));
          }
        } else if (isFailedAtBiller) {
          resolutionEvents.add(
              new SettlementPaymentFailedEvent(
                  payLinkRef,
                  normalizedBillerCode,
                  "Marked FAILED in settlement file for " + settlementDate,
                  settlementDate,
                  generatedAt));
          resolvedFailedCount++;
        }
      } else if (isFailedOrRefundedOrRejected(payLink.state())) {
        if (isSettled) {
          discrepancies.add(
              new ReconciliationDiscrepancy(
                  payLinkRef,
                  DiscrepancyType.SETTLED_AT_BILLER_FAILED_AT_PAYLINK,
                  payLink.state(),
                  payLink.amount(),
                  settlement.amount(),
                  settlement.billerReference()));
        }
      } else if (isSettled) {
        discrepancies.add(
            new ReconciliationDiscrepancy(
                payLinkRef,
                DiscrepancyType.UNEXPECTED_PAYLINK_STATE,
                payLink.state(),
                payLink.amount(),
                settlement.amount(),
                settlement.billerReference()));
      }
    }

    for (Map.Entry<String, SettlementRecord> entry : settlementByRef.entrySet()) {
      SettlementRecord settlement = entry.getValue();
      if (!seenSettlementRefs.contains(entry.getKey())
          && statusMatches(settlement.status(), "SETTLED")) {
        discrepancies.add(
            new ReconciliationDiscrepancy(
                entry.getKey(),
                DiscrepancyType.MISSING_IN_PAYLINK,
                null,
                null,
                settlement.amount(),
                settlement.billerReference()));
      }
    }

    for (Object event : resolutionEvents) {
      eventPublisher.publishEvent(event);
    }

    for (ReconciliationDiscrepancy discrepancy : discrepancies) {
      eventPublisher.publishEvent(
          new ReconciliationDiscrepancyDetectedEvent(
              normalizedBillerCode, settlementDate, discrepancy, generatedAt));
    }

    return new ReconciliationReport(
        normalizedBillerCode,
        settlementDate,
        payLinkRecords.size(),
        settlementRecords.size(),
        matchedCount,
        resolvedCompletedCount,
        resolvedFailedCount,
        List.copyOf(discrepancies),
        generatedAt);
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

  private boolean statusMatches(String status, String expected) {
    return status != null && expected.equalsIgnoreCase(status.trim());
  }

  private boolean amountsMatch(BigDecimal payLinkAmount, BigDecimal settlementAmount) {
    return payLinkAmount != null
        && settlementAmount != null
        && payLinkAmount.compareTo(settlementAmount) == 0;
  }

  private boolean isFailedOrRefundedOrRejected(PaymentState state) {
    if (state == null) {
      return false;
    }
    String name = state.name();
    return state == PaymentState.FAILED || "REFUNDED".equals(name) || "REJECTED".equals(name);
  }
}
