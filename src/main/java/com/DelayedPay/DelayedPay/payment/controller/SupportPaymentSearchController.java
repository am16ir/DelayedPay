package com.DelayedPay.DelayedPay.payment.controller;

import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView;
import com.DelayedPay.DelayedPay.payment.service.PaymentHistoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/support/payments")
public class SupportPaymentSearchController {

  private final PaymentHistoryService paymentHistoryService;

  public SupportPaymentSearchController(PaymentHistoryService paymentHistoryService) {
    this.paymentHistoryService = paymentHistoryService;
  }

  @GetMapping("/{paymentReference}")
  @PreAuthorize("hasRole('SUPPORT')")
  public ResponseEntity<PaymentHistoryView> searchPaymentHistory(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("paymentReference") String paymentReference) {
    return ResponseEntity.ok(paymentHistoryService.search(paymentReference, principal.userId()));
  }
}
