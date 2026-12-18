package com.DelayedPay.DelayedPay.reconciliation.api;

import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import com.DelayedPay.DelayedPay.reconciliation.service.ReconciliationService;
import com.DelayedPay.DelayedPay.reconciliation.service.SettlementCsvParser;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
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
  private final ObjectProvider<ReconciliationService> reconciliationServiceProvider;

  public ReconciliationAdminController(
      SettlementCsvParser settlementCsvParser,
      ObjectProvider<ReconciliationService> reconciliationServiceProvider) {
    this.settlementCsvParser = settlementCsvParser;
    this.reconciliationServiceProvider = reconciliationServiceProvider;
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
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)"),
    @ApiResponse(
        responseCode = "503",
        description = "Reconciliation service unavailable because PayLink payment lookup is absent")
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
    ReconciliationService reconciliationService = reconciliationServiceProvider.getIfAvailable();
    if (reconciliationService == null) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }

    return ResponseEntity.ok(
        reconciliationService.reconcile(
            request.billerCode(), request.settlementDate(), settlementRecords));
  }

  public record RunReconciliationRequest(
      String billerCode, LocalDate settlementDate, String csvContent) {}
}
