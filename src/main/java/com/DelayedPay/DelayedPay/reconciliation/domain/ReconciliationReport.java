package com.DelayedPay.DelayedPay.reconciliation.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ReconciliationReport(
        String billerCode,
        LocalDate settlementDate,
        int totalPayLinkRecords,
        int totalSettlementRecords,
        int matchedCount,
        int resolvedCompletedCount,
        int resolvedFailedCount,
        List<ReconciliationDiscrepancy> discrepancies,
        Instant generatedAt) {}