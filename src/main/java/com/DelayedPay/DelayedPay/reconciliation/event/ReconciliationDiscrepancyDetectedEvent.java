package com.DelayedPay.DelayedPay.reconciliation.event;

import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationDiscrepancy;
import java.time.Instant;
import java.time.LocalDate;

public record ReconciliationDiscrepancyDetectedEvent(
        String billerCode,
        LocalDate settlementDate,
        ReconciliationDiscrepancy discrepancy,
        Instant occurredAt) {}
