package com.DelayedPay.DelayedPay.reconciliation.api;

import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import com.DelayedPay.DelayedPay.reconciliation.service.ReconciliationService;
import com.DelayedPay.DelayedPay.reconciliation.service.SettlementCsvParser;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/reconciliation")
@PreAuthorize("hasRole('ADMIN')")
@Tag(
    name = "Reconciliation Administration",
    description = "Admin settlement reconciliation; requires ROLE_ADMIN")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class ReconciliationAdminController {

  private final SettlementCsvParser settlementCsvParser;
  private final ReconciliationService reconciliationService;

  public ReconciliationAdminController(
      SettlementCsvParser settlementCsvParser, ReconciliationService reconciliationService) {
    this.settlementCsvParser = settlementCsvParser;
    this.reconciliationService = reconciliationService;
  }

  @PostMapping("/run")
  @Operation(
      summary = "Run settlement reconciliation for a biller",
      description =
          "Requires ROLE_ADMIN. Parses a settlement CSV with header"
              + " paymentReference,billerReference,amount,status, reconciles it against PayLink"
              + " payments for the biller and date, and returns the reconciliation report. Matching"
              + " UNKNOWN payments are resolved synchronously through the payment module.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Reconciliation completed and report returned"),
    @ApiResponse(
        responseCode = "400",
        description =
            "Missing/invalid request body, biller code, settlement date, or settlement CSV"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)")
  })
  public ResponseEntity<ReconciliationReport> run(
      @RequestBody(required = false) RunReconciliationRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    if (request.billerCode() == null || request.billerCode().isBlank()) {
      throw new IllegalArgumentException("Biller code must not be blank");
    }
    if (request.settlementDate() == null) {
      throw new IllegalArgumentException("Settlement date must not be null");
    }

    List<SettlementRecord> settlementRecords = settlementCsvParser.parse(request.csvContent());
    return ResponseEntity.ok(
        reconciliationService.reconcile(
            request.billerCode(), request.settlementDate(), settlementRecords));
  }

  public record RunReconciliationRequest(
      @Schema(
              description = "Biller code to reconcile",
              example = "ELECTROCO",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String billerCode,
      @Schema(
              description = "Settlement date to reconcile against PayLink payments",
              example = "2026-12-18",
              requiredMode = Schema.RequiredMode.REQUIRED)
          LocalDate settlementDate,
      @Schema(
              description =
                  "Settlement CSV content with header"
                      + " paymentReference,billerReference,amount,status",
              example =
                  "paymentReference,billerReference,amount,status\n"
                      + "PAY-1,BILL-1,250.00,SETTLED",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String csvContent) {}
}
