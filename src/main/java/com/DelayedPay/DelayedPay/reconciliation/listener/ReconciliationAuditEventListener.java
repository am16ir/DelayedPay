package com.DelayedPay.DelayedPay.reconciliation.listener;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationDiscrepancy;
import com.DelayedPay.DelayedPay.reconciliation.event.ReconciliationDiscrepancyDetectedEvent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ReconciliationAuditEventListener {

    private final AuditLogger auditLogger;

    public ReconciliationAuditEventListener(AuditLogger auditLogger) {
        this.auditLogger = auditLogger;
    }

    @EventListener
    public void onDiscrepancyDetected(ReconciliationDiscrepancyDetectedEvent event) {
        ReconciliationDiscrepancy d = event.discrepancy();
        auditLogger.record(
                "SYSTEM",
                "RECONCILIATION",
                "BILL_PAYMENT",
                d.paymentReference(),
                null,
                null,
                d.type().name(),
                "biller="
                + event.billerCode()
                + ",date="
                + event.settlementDate()
                + ",payLinkState="
                + d.payLinkState()
                + ",payLinkAmount="
                + formatAmount(d.payLinkAmount())
                + ",settlementAmount="
                + formatAmount(d.settlementAmount())
                + ",billerReference="
                + d.billerReference());
    }

    private String formatAmount(BigDecimal amount) {
        if (amount == null) {
            return "null";
        }
        BigDecimal normalized = amount.stripTrailingZeros();
        return normalized.scale() <= 2
                ? normalized.setScale(2, RoundingMode.UNNECESSARY).toPlainString()
                : normalized.toPlainString();
    }
}
