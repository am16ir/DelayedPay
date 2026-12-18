package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "customers")
public class Customer {

  public static final BigDecimal DEFAULT_BASIC_DAILY_LIMIT = new BigDecimal("5000.00");

  @Id
  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "mobile_number", length = 11, nullable = false, unique = true)
  private String mobileNumber;

  @Column(name = "national_id", length = 14, nullable = false, unique = true)
  private String nationalId;

  @Column(name = "date_of_birth", nullable = false, updatable = false)
  private LocalDate dateOfBirth;

  @Enumerated(EnumType.STRING)
  @Column(name = "tier", length = 20, nullable = false)
  private VerificationTier tier;

  @Column(name = "daily_bill_limit", precision = 12, scale = 2, nullable = false)
  private BigDecimal dailyBillLimit;

  @Column(name = "verified_at")
  private Instant verifiedAt;

  protected Customer() {}

  public Customer(UUID userId, String mobileNumber, String nationalId, LocalDate dateOfBirth) {
    this(
        userId,
        mobileNumber,
        nationalId,
        dateOfBirth,
        VerificationTier.BASIC,
        DEFAULT_BASIC_DAILY_LIMIT,
        null);
  }

  public Customer(
      UUID userId,
      String mobileNumber,
      String nationalId,
      LocalDate dateOfBirth,
      VerificationTier tier,
      BigDecimal dailyBillLimit,
      Instant verifiedAt) {
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.mobileNumber = Objects.requireNonNull(mobileNumber, "mobileNumber must not be null");
    this.nationalId = Objects.requireNonNull(nationalId, "nationalId must not be null");
    this.dateOfBirth = Objects.requireNonNull(dateOfBirth, "dateOfBirth must not be null");
    this.tier = Objects.requireNonNull(tier, "tier must not be null");
    this.dailyBillLimit = Objects.requireNonNull(dailyBillLimit, "dailyBillLimit must not be null");
    this.verifiedAt = verifiedAt;
  }

  public void upgradeToVerified(BigDecimal verifiedDailyLimit, Instant verifiedAt) {
    this.tier = VerificationTier.VERIFIED;
    this.dailyBillLimit =
        Objects.requireNonNull(verifiedDailyLimit, "verifiedDailyLimit must not be null");
    this.verifiedAt = Objects.requireNonNull(verifiedAt, "verifiedAt must not be null");
  }

  public UUID getUserId() {
    return userId;
  }

  public String getMobileNumber() {
    return mobileNumber;
  }

  public String getNationalId() {
    return nationalId;
  }

  public LocalDate getDateOfBirth() {
    return dateOfBirth;
  }

  public VerificationTier getTier() {
    return tier;
  }

  public void setTier(VerificationTier tier) {
    this.tier = Objects.requireNonNull(tier, "tier must not be null");
  }

  public BigDecimal getDailyBillLimit() {
    return dailyBillLimit;
  }

  public void setDailyBillLimit(BigDecimal dailyBillLimit) {
    this.dailyBillLimit = Objects.requireNonNull(dailyBillLimit, "dailyBillLimit must not be null");
  }

  public Instant getVerifiedAt() {
    return verifiedAt;
  }

  public void setVerifiedAt(Instant verifiedAt) {
    this.verifiedAt = verifiedAt;
  }
}
