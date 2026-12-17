package com.DelayedPay.DelayedPay.payment.controller;

import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView;
import com.DelayedPay.DelayedPay.payment.service.PaymentHistoryService;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/support/payments")
@Tag(name = "Support Search", description = "Payment history lookup endpoints for support staff")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class SupportPaymentSearchController {

  private final PaymentHistoryService paymentHistoryService;

  public SupportPaymentSearchController(PaymentHistoryService paymentHistoryService) {
    this.paymentHistoryService = paymentHistoryService;
  }

  @GetMapping("/{paymentReference}")
  @PreAuthorize("hasRole('SUPPORT')")
  @Operation(
      summary = "Search payment history by reference",
      description =
          "Returns the payment summary, hold details, state timeline, ledger entries, and"
              + " notification history. Requires ROLE_SUPPORT.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment history found"),
    @ApiResponse(responseCode = "400", description = "Invalid payment reference format"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-SUPPORT role; audit logged)"),
    @ApiResponse(responseCode = "404", description = "Payment reference not found")
  })
  public ResponseEntity<PaymentHistoryView> searchPaymentHistory(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("paymentReference") String paymentReference) {
    return ResponseEntity.ok(paymentHistoryService.search(paymentReference, principal.userId()));
  }
}
