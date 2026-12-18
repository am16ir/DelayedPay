package com.DelayedPay.DelayedPay.payment.controller;

import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService.SubmitPaymentCommand;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService.SubmitPaymentResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class BillPaymentController {

  private final BillPaymentSubmissionService submissionService;

  public BillPaymentController(BillPaymentSubmissionService submissionService) {
    this.submissionService = submissionService;
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('CUSTOMER','AGENT')")
  public ResponseEntity<SubmitPaymentResult> submit(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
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
}
