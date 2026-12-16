package com.DelayedPay.DelayedPay.accounts.controller;

import com.DelayedPay.DelayedPay.accounts.domain.KycRequest;
import com.DelayedPay.DelayedPay.accounts.domain.KycStatus;
import com.DelayedPay.DelayedPay.accounts.service.KycService;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class KycController {

  private final KycService kycService;

  public KycController(KycService kycService) {
    this.kycService = kycService;
  }

  @PostMapping("/kyc")
  @PreAuthorize("hasRole('CUSTOMER')")
  public ResponseEntity<KycRequestResponse> submitKyc(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody SubmitKycRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    KycRequest submitted =
        kycService.submitKyc(
            principal.userId(),
            request.nationalIdFrontRef(),
            request.nationalIdBackRef(),
            request.liveSelfieRef());
    return ResponseEntity.status(HttpStatus.CREATED).body(KycRequestResponse.from(submitted));
  }

  @PostMapping("/admin/kyc/{id}/approve")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<KycRequestResponse> approveKyc(
      @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable("id") UUID id) {
    KycRequest approved = kycService.approveKyc(id, principal.userId());
    return ResponseEntity.ok(KycRequestResponse.from(approved));
  }

  @PostMapping("/admin/kyc/{id}/reject")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<KycRequestResponse> rejectKyc(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("id") UUID id,
      @RequestBody RejectKycRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    KycRequest rejected = kycService.rejectKyc(id, principal.userId(), request.rejectionReason());
    return ResponseEntity.ok(KycRequestResponse.from(rejected));
  }

  public record SubmitKycRequest(
      String nationalIdFrontRef, String nationalIdBackRef, String liveSelfieRef) {}

  public record RejectKycRequest(String rejectionReason) {}

  public record KycRequestResponse(
      UUID kycRequestId,
      UUID customerId,
      UUID reviewedByAdminId,
      KycStatus status,
      String rejectionReason,
      Instant submittedAt,
      Instant reviewedAt) {

    public static KycRequestResponse from(KycRequest kyc) {
      return new KycRequestResponse(
          kyc.getKycRequestId(),
          kyc.getCustomerId(),
          kyc.getReviewedByAdminId(),
          kyc.getStatus(),
          kyc.getRejectionReason(),
          kyc.getSubmittedAt(),
          kyc.getReviewedAt());
    }
  }
}
