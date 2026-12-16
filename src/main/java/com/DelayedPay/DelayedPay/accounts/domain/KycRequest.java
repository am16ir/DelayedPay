package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "kyc_requests")
public class KycRequest {

  @Id
  @Column(name = "kyc_request_id", nullable = false, updatable = false)
  private UUID kycRequestId;

  @Column(name = "customer_id", nullable = false, updatable = false)
  private UUID customerId;

  @Column(name = "reviewed_by_admin_id")
  private UUID reviewedByAdminId;

  @Column(name = "national_id_front_ref", length = 512, nullable = false, updatable = false)
  private String nationalIdFrontRef;

  @Column(name = "national_id_back_ref", length = 512, nullable = false, updatable = false)
  private String nationalIdBackRef;

  @Column(name = "live_selfie_ref", length = 512, nullable = false, updatable = false)
  private String liveSelfieRef;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", length = 20, nullable = false)
  private KycStatus status;

  @Column(name = "rejection_reason", length = 500)
  private String rejectionReason;

  @Column(name = "submitted_at", nullable = false, updatable = false)
  private Instant submittedAt;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  protected KycRequest() {}

  public KycRequest(
      UUID kycRequestId,
      UUID customerId,
      String nationalIdFrontRef,
      String nationalIdBackRef,
      String liveSelfieRef,
      Instant submittedAt) {
    this.kycRequestId = Objects.requireNonNull(kycRequestId, "kycRequestId must not be null");
    this.customerId = Objects.requireNonNull(customerId, "customerId must not be null");
    this.nationalIdFrontRef =
        Objects.requireNonNull(nationalIdFrontRef, "nationalIdFrontRef must not be null");
    this.nationalIdBackRef =
        Objects.requireNonNull(nationalIdBackRef, "nationalIdBackRef must not be null");
    this.liveSelfieRef = Objects.requireNonNull(liveSelfieRef, "liveSelfieRef must not be null");
    this.status = KycStatus.PENDING_REVIEW;
    this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt must not be null");
  }

  public void approve(UUID adminId, Instant reviewedAt) {
    this.reviewedByAdminId = Objects.requireNonNull(adminId, "adminId must not be null");
    this.status = KycStatus.APPROVED;
    this.rejectionReason = null;
    this.reviewedAt = Objects.requireNonNull(reviewedAt, "reviewedAt must not be null");
  }

  public void reject(UUID adminId, String rejectionReason, Instant reviewedAt) {
    this.reviewedByAdminId = Objects.requireNonNull(adminId, "adminId must not be null");
    this.status = KycStatus.REJECTED;
    this.rejectionReason =
        Objects.requireNonNull(rejectionReason, "rejectionReason must not be null");
    this.reviewedAt = Objects.requireNonNull(reviewedAt, "reviewedAt must not be null");
  }

  public UUID getKycRequestId() {
    return kycRequestId;
  }

  public UUID getCustomerId() {
    return customerId;
  }

  public UUID getReviewedByAdminId() {
    return reviewedByAdminId;
  }

  public String getNationalIdFrontRef() {
    return nationalIdFrontRef;
  }

  public String getNationalIdBackRef() {
    return nationalIdBackRef;
  }

  public String getLiveSelfieRef() {
    return liveSelfieRef;
  }

  public KycStatus getStatus() {
    return status;
  }

  public String getRejectionReason() {
    return rejectionReason;
  }

  public Instant getSubmittedAt() {
    return submittedAt;
  }

  public Instant getReviewedAt() {
    return reviewedAt;
  }
}
