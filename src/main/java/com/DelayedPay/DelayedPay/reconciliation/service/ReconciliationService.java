package com.DelayedPay.DelayedPay.reconciliation.service;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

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
        throw new UnsupportedOperationException("Not implemented yet");
    }
}
