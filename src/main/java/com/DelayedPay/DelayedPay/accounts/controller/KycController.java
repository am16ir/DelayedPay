package com.DelayedPay.DelayedPay.accounts.controller;

import com.DelayedPay.DelayedPay.accounts.domain.KycRequest;
import com.DelayedPay.DelayedPay.accounts.domain.KycStatus;
import com.DelayedPay.DelayedPay.accounts.service.KycService;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "KYC", description = "Customer KYC submission and admin review endpoints")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class KycController {

  private final KycService kycService;

  public KycController(KycService kycService) {
    this.kycService = kycService;
  }

  @PostMapping("/kyc")
  @PreAuthorize("hasRole('CUSTOMER')")
  @Operation(
      summary = "Submit a KYC upgrade request",
      description =
          "Requires ROLE_CUSTOMER. Submits artifact metadata for review while the customer"
              + " remains BASIC until an admin approves the request.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "KYC request submitted for review"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid request body or missing/invalid artifact references"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description = "Forbidden (non-CUSTOMER role or blocked customer)"),
    @ApiResponse(responseCode = "404", description = "Customer, user, or wallet not found"),
    @ApiResponse(
        responseCode = "409",
        description = "Customer is already VERIFIED or has a pending KYC request"),
    @ApiResponse(
        responseCode = "422",
        description = "Daily rejected KYC attempt limit has been reached")
  })
  public ResponseEntity<KycRequestResponse> submitKyc(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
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
  @Operation(
      summary = "Approve a pending KYC request",
      description =
          "Requires ROLE_ADMIN. Approves a PENDING_REVIEW KYC request and upgrades the customer"
              + " profile to VERIFIED. Admins cannot review their own request.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "KYC request approved"),
    @ApiResponse(responseCode = "400", description = "Malformed KYC request path identifier"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description =
            "Forbidden (non-ADMIN role, inactive/blocked admin, self-review, or blocked customer)"),
    @ApiResponse(
        responseCode = "404",
        description = "KYC request, customer, user, or wallet not found"),
    @ApiResponse(
        responseCode = "409",
        description = "KYC request is not PENDING_REVIEW or customer is already VERIFIED")
  })
  public ResponseEntity<KycRequestResponse> approveKyc(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("id") UUID id) {
    KycRequest approved = kycService.approveKyc(id, principal.userId());
    return ResponseEntity.ok(KycRequestResponse.from(approved));
  }

  @PostMapping("/admin/kyc/{id}/reject")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(
      summary = "Reject a pending KYC request",
      description =
          "Requires ROLE_ADMIN. Rejects a PENDING_REVIEW KYC request with a reason. Admins"
              + " cannot review their own request.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "KYC request rejected"),
    @ApiResponse(
        responseCode = "400",
        description = "Malformed path identifier, missing body, or invalid rejection reason"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description = "Forbidden (non-ADMIN role, inactive/blocked admin, or self-review)"),
    @ApiResponse(
        responseCode = "404",
        description = "KYC request, customer, user, or wallet not found"),
    @ApiResponse(responseCode = "409", description = "KYC request is not PENDING_REVIEW")
  })
  public ResponseEntity<KycRequestResponse> rejectKyc(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("id") UUID id,
      @RequestBody RejectKycRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    KycRequest rejected = kycService.rejectKyc(id, principal.userId(), request.rejectionReason());
    return ResponseEntity.ok(KycRequestResponse.from(rejected));
  }

  public record SubmitKycRequest(
      @Schema(
              description = "Reference to the national ID front image artifact",
              example = "kyc/national-id-front.jpg",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String nationalIdFrontRef,
      @Schema(
              description = "Reference to the national ID back image artifact",
              example = "kyc/national-id-back.jpg",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String nationalIdBackRef,
      @Schema(
              description = "Reference to the live selfie image artifact",
              example = "kyc/live-selfie.jpg",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String liveSelfieRef) {}

  public record RejectKycRequest(
      @Schema(
              description = "Rejection reason between 1 and 500 characters",
              example = "Document image is unreadable",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String rejectionReason) {}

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
