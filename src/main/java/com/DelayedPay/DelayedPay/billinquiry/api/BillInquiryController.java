package com.DelayedPay.DelayedPay.billinquiry.api;

import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.BillNotFoundException;
import com.DelayedPay.DelayedPay.billinquiry.application.BillInquiryService;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuote;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillNotPayableException;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView;
import com.DelayedPay.DelayedPay.shared.ApiErrorResponse;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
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
@RequestMapping("/api/v1/bill-inquiries")
@PreAuthorize("hasAnyRole('CUSTOMER','AGENT')")
@Tag(
    name = "Bill Inquiry",
    description = "Bill inquiry and fee breakdown preview; requires ROLE_CUSTOMER or ROLE_AGENT")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class BillInquiryController {

  public record BillInquiryRequest(
      @Schema(
              description = "Biller code to inquire about",
              example = "ELECTROCO",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String billerCode,
      @Schema(
              description = "Bill reference matching the biller's input schema",
              example = "100123",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String billRef,
      @Schema(
              description =
                  "Top-up amount in EGP for billers that do not support inquiry; omit for"
                      + " standard billers",
              example = "250.00")
          BigDecimal amount) {}

  public record BillInquiryResponse(
      UUID inquiryId,
      String billerCode,
      String billerName,
      String billRef,
      String billerReference,
      BigDecimal principalAmount,
      BigDecimal serviceFee,
      boolean promoApplied,
      BigDecimal totalAmount,
      @JsonFormat(
              pattern = PaymentHistoryView.CAIRO_TIMESTAMP_PATTERN,
              timezone = PaymentHistoryView.CAIRO_TIMEZONE)
          Instant createdAt,
      @JsonFormat(
              pattern = PaymentHistoryView.CAIRO_TIMESTAMP_PATTERN,
              timezone = PaymentHistoryView.CAIRO_TIMEZONE)
          Instant expiresAt) {

    public static BillInquiryResponse from(BillInquiryQuote quote) {
      return new BillInquiryResponse(
          quote.inquiryId(),
          quote.billerCode(),
          quote.billerName(),
          quote.billRef(),
          quote.billerReference(),
          quote.principalAmount(),
          quote.serviceFee(),
          quote.promoApplied(),
          quote.totalAmount(),
          quote.createdAt(),
          quote.expiresAt());
    }
  }

  private final BillInquiryService service;

  public BillInquiryController(BillInquiryService service) {
    this.service = service;
  }

  @PostMapping
  @Operation(
      summary = "Submit a bill inquiry and preview the fee breakdown",
      description =
          "Requires ROLE_CUSTOMER or ROLE_AGENT. Validates the target biller is enabled and the"
              + " bill reference matches its input schema, queries the external biller adapter,"
              + " calculates the exact service fee (0.00 during an active promo), and persists a"
              + " time-bound quote. No wallet funds are held or deducted. For top-up billers that"
              + " do not support inquiry, provide amount to preview the top-up.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Bill inquiry quote created"),
    @ApiResponse(
        responseCode = "400",
        description =
            "Invalid/missing biller code, bill reference schema validation failure, or amount"
                + " missing/invalid for a top-up biller"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-CUSTOMER/AGENT or blocked)"),
    @ApiResponse(responseCode = "404", description = "Biller not found or bill not found"),
    @ApiResponse(responseCode = "409", description = "Biller disabled or bill not payable"),
    @ApiResponse(
        responseCode = "503",
        description = "Biller adapter is temporarily unavailable or returned no result")
  })
  public ResponseEntity<BillInquiryResponse> inquire(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody BillInquiryRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    BillInquiryQuote quote =
        service.inquire(
            principal.userId(), request.billerCode(), request.billRef(), request.amount());
    return ResponseEntity.status(HttpStatus.CREATED).body(BillInquiryResponse.from(quote));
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

  @ExceptionHandler(BillNotFoundException.class)
  public ResponseEntity<ApiErrorResponse> handleBillNotFound(
      BillNotFoundException ex, HttpServletRequest request) {
    return errorResponse(HttpStatus.NOT_FOUND, "BILL_NOT_FOUND", ex.getMessage(), request);
  }

  @ExceptionHandler(BillNotPayableException.class)
  public ResponseEntity<ApiErrorResponse> handleBillNotPayable(
      BillNotPayableException ex, HttpServletRequest request) {
    return errorResponse(HttpStatus.CONFLICT, "BILL_NOT_PAYABLE", ex.getMessage(), request);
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
