package com.DelayedPay.DelayedPay.payment.controller;

import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService.SubmitPaymentCommand;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService.SubmitPaymentResult;
import com.DelayedPay.DelayedPay.shared.ApiErrorResponse;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Bill Payments", description = "Bill payment submission and idempotent replay endpoint")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class BillPaymentController {

  private final BillPaymentSubmissionService submissionService;

  public BillPaymentController(BillPaymentSubmissionService submissionService) {
    this.submissionService = submissionService;
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('CUSTOMER','AGENT')")
  @Operation(
      summary = "Submit a bill payment",
      description =
          "Requires ROLE_CUSTOMER or ROLE_AGENT. Runs validation, fee calculation, fraud checks,"
              + " funds hold, and biller submission. Returns 201 for a new payment or 200 when"
              + " replaying an existing idempotency key. Agent submissions require an active POS"
              + " terminal owned by the authenticated agent.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Payment submitted or processed"),
    @ApiResponse(
        responseCode = "200",
        description = "Idempotent replay of an existing payment result"),
    @ApiResponse(
        responseCode = "400",
        description =
            "Invalid request body, amount, bill reference, idempotency key, or linked account"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description =
            "Forbidden (non-CUSTOMER/AGENT role, or inactive/foreign agent POS terminal)"),
    @ApiResponse(responseCode = "404", description = "Biller not found"),
    @ApiResponse(responseCode = "409", description = "Biller is disabled"),
    @ApiResponse(responseCode = "500", description = "Unexpected server error")
  })
  public ResponseEntity<SubmitPaymentResult> submit(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody SubmitPaymentCommand request) {
    if (principal == null || principal.accountId() == null) {
      throw new IllegalArgumentException("No financial account is linked to this user");
    }
    SubmitPaymentResult result =
        submissionService.submit(
            principal.userId(),
            principal.accountId(),
            principal.role(),
            principal.identifier(),
            request);
    HttpStatus status = result.idempotentReplay() ? HttpStatus.OK : HttpStatus.CREATED;
    return ResponseEntity.status(status).body(result);
  }

  @ExceptionHandler(BillerNotFoundException.class)
  public ResponseEntity<ApiErrorResponse> handleBillerNotFound(
      BillerNotFoundException ex, HttpServletRequest request) {
    return errorResponse(HttpStatus.NOT_FOUND, "BILLER_NOT_FOUND", ex.getMessage(), request);
  }

  @ExceptionHandler(BillerDisabledException.class)
  public ResponseEntity<ApiErrorResponse> handleBillerDisabled(
      BillerDisabledException ex, HttpServletRequest request) {
    return errorResponse(HttpStatus.CONFLICT, "BILLER_DISABLED", ex.getMessage(), request);
  }

  private static ResponseEntity<ApiErrorResponse> errorResponse(
      HttpStatus status, String errorCode, String message, HttpServletRequest request) {
    ApiErrorResponse body =
        new ApiErrorResponse(
            Instant.now(),
            status.value(),
            errorCode,
            message != null ? message : errorCode,
            request.getRequestURI());
    return ResponseEntity.status(status).body(body);
  }
}
