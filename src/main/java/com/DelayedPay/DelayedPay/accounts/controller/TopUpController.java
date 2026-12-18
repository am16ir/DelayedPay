package com.DelayedPay.DelayedPay.accounts.controller;

import com.DelayedPay.DelayedPay.accounts.service.TopUpResult;
import com.DelayedPay.DelayedPay.accounts.service.TopUpService;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/top-ups")
@Tag(name = "Top Up", description = "Customer card and agent cash wallet top-up endpoints")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class TopUpController {

  private final TopUpService topUpService;

  public TopUpController(TopUpService topUpService) {
    this.topUpService = topUpService;
  }

  @PostMapping("/card")
  @PreAuthorize("hasRole('CUSTOMER')")
  @Operation(
      summary = "Top up a customer wallet using a simulated card",
      description =
          "Requires ROLE_CUSTOMER. Validates the simulated card details and minimum/maximum"
              + " limits. Returns 201 for a new top-up or 200 when replaying an existing"
              + " idempotency key.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Top-up completed"),
    @ApiResponse(responseCode = "200", description = "Idempotent replay of an existing top-up"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid request body, idempotency key, amount, or simulated card details"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description = "Forbidden (non-CUSTOMER role or blocked customer)"),
    @ApiResponse(responseCode = "404", description = "Customer, user, or wallet not found"),
    @ApiResponse(
        responseCode = "409",
        description = "Idempotency key already bound to a conflicting transaction or channel"),
    @ApiResponse(
        responseCode = "422",
        description = "Amount is outside tier limits or the simulated card was declined"),
    @ApiResponse(responseCode = "500", description = "Unexpected server error")
  })
  public ResponseEntity<TopUpResult> topUpByCard(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody CardTopUpRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    TopUpResult result =
        topUpService.topUpBySimulatedCard(
            principal.userId(),
            request.idempotencyKey(),
            request.amount(),
            request.cardNumber(),
            request.expiryMonthYear(),
            request.cvv());
    HttpStatus status = result.idempotentReplay() ? HttpStatus.OK : HttpStatus.CREATED;
    return ResponseEntity.status(status).body(result);
  }

  @PostMapping("/agent-cash")
  @PreAuthorize("hasRole('AGENT')")
  @Operation(
      summary = "Top up a customer wallet with agent cash",
      description =
          "Requires ROLE_AGENT. Uses an active POS terminal owned by the authenticated agent."
              + " Returns 201 for a new top-up or 200 when replaying an existing idempotency key.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Top-up completed"),
    @ApiResponse(responseCode = "200", description = "Idempotent replay of an existing top-up"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid request body, mobile number, idempotency key, or amount"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description =
            "Forbidden (non-AGENT role, blocked agent, inactive/foreign POS terminal, or blocked customer)"),
    @ApiResponse(
        responseCode = "404",
        description = "Agent, terminal, customer, user, or wallet not found"),
    @ApiResponse(
        responseCode = "409",
        description = "Idempotency key already bound to a conflicting transaction or channel"),
    @ApiResponse(
        responseCode = "422",
        description = "Amount is below the minimum or exceeds tier limits"),
    @ApiResponse(responseCode = "500", description = "Unexpected server error")
  })
  public ResponseEntity<TopUpResult> topUpByAgentCash(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody AgentCashTopUpRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    TopUpResult result =
        topUpService.topUpByAgentCash(
            principal.userId(),
            request.posTerminalAccountId(),
            request.customerMobileNumber(),
            request.idempotencyKey(),
            request.amount());
    HttpStatus status = result.idempotentReplay() ? HttpStatus.OK : HttpStatus.CREATED;
    return ResponseEntity.status(status).body(result);
  }

  public record CardTopUpRequest(
      String idempotencyKey,
      BigDecimal amount,
      String cardNumber,
      String expiryMonthYear,
      String cvv) {}

  public record AgentCashTopUpRequest(
      UUID posTerminalAccountId,
      String customerMobileNumber,
      String idempotencyKey,
      BigDecimal amount) {}
}
