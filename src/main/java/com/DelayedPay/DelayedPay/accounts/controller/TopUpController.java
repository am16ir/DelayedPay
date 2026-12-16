package com.DelayedPay.DelayedPay.accounts.controller;

import com.DelayedPay.DelayedPay.accounts.service.TopUpResult;
import com.DelayedPay.DelayedPay.accounts.service.TopUpService;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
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
public class TopUpController {

  private final TopUpService topUpService;

  public TopUpController(TopUpService topUpService) {
    this.topUpService = topUpService;
  }

  @PostMapping("/card")
  @PreAuthorize("hasRole('CUSTOMER')")
  public ResponseEntity<TopUpResult> topUpByCard(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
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
  public ResponseEntity<TopUpResult> topUpByAgentCash(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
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
