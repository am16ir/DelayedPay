package com.DelayedPay.DelayedPay.reconciliation.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Settlement reconciliation report for a biller and date")
public record ReconciliationReport(
    @Schema(
            description = "Normalized biller code that was reconciled",
            example = "ELECTROCO",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String billerCode,
    @Schema(
            description = "Settlement date that was reconciled",
            example = "2026-12-18",
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDate settlementDate,
    @Schema(
            description = "Number of PayLink payment records considered",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int totalPayLinkRecords,
    @Schema(
            description = "Number of settlement CSV records considered",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int totalSettlementRecords,
    @Schema(
            description = "Number of matched records with equal amounts",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int matchedCount,
    @Schema(
            description = "Number of UNKNOWN payments resolved as completed",
            example = "0",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int resolvedCompletedCount,
    @Schema(
            description = "Number of UNKNOWN payments resolved as failed",
            example = "0",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int resolvedFailedCount,
    @Schema(
            description = "Discrepancies detected during reconciliation",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<ReconciliationDiscrepancy> discrepancies,
    @Schema(
            description = "Timestamp when the report was generated",
            example = "2026-12-18T12:00:00Z",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Instant generatedAt) {}
