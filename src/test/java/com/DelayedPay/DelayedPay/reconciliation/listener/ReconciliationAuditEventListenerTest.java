package com.DelayedPay.DelayedPay.reconciliation.listener;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.reconciliation.domain.DiscrepancyType;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationDiscrepancy;
import com.DelayedPay.DelayedPay.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ReconciliationAuditEventListenerTest {

  @Test
  void onDiscrepancyDetected_recordsFormattedEntryInAuditLog() {
    AuditLogger auditLogger = mock(AuditLogger.class);
    ReconciliationAuditEventListener listener = new ReconciliationAuditEventListener(auditLogger);

    ReconciliationDiscrepancy discrepancy =
        new ReconciliationDiscrepancy(
            "PAY-UNK-2",
            DiscrepancyType.AMOUNT_MISMATCH,
            PaymentState.UNKNOWN,
            new BigDecimal("200"),
            new BigDecimal("250.5"),
            "ELC-2");

    listener.onDiscrepancyDetected(
        new ReconciliationDiscrepancyDetectedEvent(
            "ELECTROCO",
            LocalDate.of(2026, 12, 17),
            discrepancy,
            Instant.parse("2026-12-18T00:05:00Z")));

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
                    + "payLinkAmount=200.00,settlementAmount=250.50,billerReference=ELC-2"));
    verifyNoMoreInteractions(auditLogger);
  }
}
