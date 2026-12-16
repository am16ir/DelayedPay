package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.Admin;
import com.DelayedPay.DelayedPay.accounts.domain.Customer;
import com.DelayedPay.DelayedPay.accounts.domain.KycRequest;
import com.DelayedPay.DelayedPay.accounts.domain.KycStatus;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.domain.VerificationTier;
import com.DelayedPay.DelayedPay.accounts.domain.Wallet;
import com.DelayedPay.DelayedPay.accounts.repository.AdminRepository;
import com.DelayedPay.DelayedPay.accounts.repository.CustomerRepository;
import com.DelayedPay.DelayedPay.accounts.repository.KycRequestRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.accounts.repository.WalletRepository;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.shared.AccountNotFoundException;
import com.DelayedPay.DelayedPay.shared.AccountStateConflictException;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import com.DelayedPay.DelayedPay.shared.LimitExceededException;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KycService {

  public static final BigDecimal VERIFIED_DAILY_BILL_LIMIT = new BigDecimal("30000.00");
  public static final long MAX_DAILY_REJECTED_ATTEMPTS = 3L;
  private static final int MAX_ARTIFACT_REF_LENGTH = 512;
  private static final int MAX_REJECTION_REASON_LENGTH = 500;

  private final UserRepository userRepository;
  private final CustomerRepository customerRepository;
  private final AdminRepository adminRepository;
  private final WalletRepository walletRepository;
  private final KycRequestRepository kycRequestRepository;
  private final AccountLockGuard accountLockGuard;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public KycService(
      UserRepository userRepository,
      CustomerRepository customerRepository,
      AdminRepository adminRepository,
      WalletRepository walletRepository,
      KycRequestRepository kycRequestRepository,
      AccountLockGuard accountLockGuard,
      AuditLogger auditLogger,
      Clock clock) {
    this.userRepository = userRepository;
    this.customerRepository = customerRepository;
    this.adminRepository = adminRepository;
    this.walletRepository = walletRepository;
    this.kycRequestRepository = kycRequestRepository;
    this.accountLockGuard = accountLockGuard;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Transactional
  public KycRequest submitKyc(
      UUID customerId, String nationalIdFrontRef, String nationalIdBackRef, String liveSelfieRef) {
    Objects.requireNonNull(customerId, "customerId must not be null");
    validateArtifactRef(nationalIdFrontRef, "nationalIdFrontRef");
    validateArtifactRef(nationalIdBackRef, "nationalIdBackRef");
    validateArtifactRef(liveSelfieRef, "liveSelfieRef");

    Wallet wallet =
        walletRepository
            .findByCustomerId(customerId)
            .orElseThrow(
                () -> new AccountNotFoundException("Wallet not found for customer: " + customerId));
    accountLockGuard.lockAccount(wallet.getAccountId());

    Instant now = Instant.now(clock);
    User user =
        userRepository
            .findById(customerId)
            .orElseThrow(() -> new AccountNotFoundException("User not found: " + customerId));
    if (user.isBlocked(now)) {
      throw new UnauthorizedOperationException(
          "Blocked customer account cannot submit KYC verification: " + customerId);
    }

    Customer customer =
        customerRepository
            .findById(customerId)
            .orElseThrow(
                () -> new AccountNotFoundException("Customer profile not found: " + customerId));
    if (customer.getTier() == VerificationTier.VERIFIED) {
      throw new AccountStateConflictException(
          "Customer profile is already permanently VERIFIED: " + customerId);
    }

    if (kycRequestRepository.existsByCustomerIdAndStatus(customerId, KycStatus.PENDING_REVIEW)) {
      throw new AccountStateConflictException(
          "Customer already has an active KYC request in PENDING_REVIEW");
    }

    LocalDate todayCairo = ZonedDateTime.ofInstant(now, ClockConfig.CAIRO_ZONE).toLocalDate();
    Instant startOfDay = todayCairo.atStartOfDay(ClockConfig.CAIRO_ZONE).toInstant();
    Instant startOfNextDay =
        todayCairo.plusDays(1).atStartOfDay(ClockConfig.CAIRO_ZONE).toInstant();

    long rejectedToday =
        kycRequestRepository
            .countByCustomerIdAndStatusAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(
                customerId, KycStatus.REJECTED, startOfDay, startOfNextDay);
    if (rejectedToday >= MAX_DAILY_REJECTED_ATTEMPTS) {
      throw new LimitExceededException(
          "Customer has reached the maximum of "
              + MAX_DAILY_REJECTED_ATTEMPTS
              + " rejected KYC attempts for today");
    }

    KycRequest kycRequest =
        new KycRequest(
            UUID.randomUUID(),
            customerId,
            nationalIdFrontRef.trim(),
            nationalIdBackRef.trim(),
            liveSelfieRef.trim(),
            now);
    KycRequest savedRequest = kycRequestRepository.saveAndFlush(kycRequest);

    auditLogger.record(
        customerId.toString(),
        "KycService",
        "KYC_REQUEST",
        savedRequest.getKycRequestId().toString(),
        "KYC_SUBMITTED",
        "Submitted KYC verification artifacts for customer " + customerId);

    return savedRequest;
  }

  @Transactional
  public KycRequest approveKyc(UUID kycRequestId, UUID adminUserId) {
    Objects.requireNonNull(kycRequestId, "kycRequestId must not be null");
    Objects.requireNonNull(adminUserId, "adminUserId must not be null");

    Instant now = Instant.now(clock);
    verifyActiveUnblockedAdmin(adminUserId, now);

    KycRequest initialRequest =
        kycRequestRepository
            .findById(kycRequestId)
            .orElseThrow(
                () -> new AccountNotFoundException("KYC request not found: " + kycRequestId));

    UUID customerId = initialRequest.getCustomerId();
    if (adminUserId.equals(customerId)) {
      throw new UnauthorizedOperationException(
          "Administrators are strictly prohibited from reviewing their own KYC request");
    }

    Wallet wallet =
        walletRepository
            .findByCustomerId(customerId)
            .orElseThrow(
                () -> new AccountNotFoundException("Wallet not found for customer: " + customerId));
    accountLockGuard.lockAccount(wallet.getAccountId());

    KycRequest kycRequest =
        kycRequestRepository
            .findById(kycRequestId)
            .orElseThrow(
                () -> new AccountNotFoundException("KYC request not found: " + kycRequestId));

    if (kycRequest.getStatus() != KycStatus.PENDING_REVIEW) {
      throw new AccountStateConflictException(
          "KYC request is not in PENDING_REVIEW state: " + kycRequest.getStatus());
    }

    User customerUser =
        userRepository
            .findById(customerId)
            .orElseThrow(() -> new AccountNotFoundException("User not found: " + customerId));
    if (customerUser.isBlocked(now)) {
      throw new UnauthorizedOperationException(
          "Cannot approve KYC upgrade for a blocked customer account: " + customerId);
    }

    Customer customer =
        customerRepository
            .findById(customerId)
            .orElseThrow(
                () -> new AccountNotFoundException("Customer profile not found: " + customerId));
    if (customer.getTier() == VerificationTier.VERIFIED) {
      throw new AccountStateConflictException(
          "Customer profile is already permanently VERIFIED: " + customerId);
    }

    kycRequest.approve(adminUserId, now);
    KycRequest approvedRequest = kycRequestRepository.saveAndFlush(kycRequest);

    customer.upgradeToVerified(VERIFIED_DAILY_BILL_LIMIT, now);
    customerRepository.saveAndFlush(customer);

    auditLogger.record(
        adminUserId.toString(),
        "KycService",
        "KYC_REQUEST",
        approvedRequest.getKycRequestId().toString(),
        "KYC_APPROVED",
        "Approved KYC request for customer "
            + customerId
            + "; upgraded tier to VERIFIED with daily limit "
            + VERIFIED_DAILY_BILL_LIMIT
            + " EGP");

    return approvedRequest;
  }

  @Transactional
  public KycRequest rejectKyc(UUID kycRequestId, UUID adminUserId, String rejectionReason) {
    Objects.requireNonNull(kycRequestId, "kycRequestId must not be null");
    Objects.requireNonNull(adminUserId, "adminUserId must not be null");
    if (rejectionReason == null
        || rejectionReason.isBlank()
        || rejectionReason.trim().length() > MAX_REJECTION_REASON_LENGTH) {
      throw new IllegalArgumentException(
          "rejectionReason must be between 1 and " + MAX_REJECTION_REASON_LENGTH + " characters");
    }

    Instant now = Instant.now(clock);
    verifyActiveUnblockedAdmin(adminUserId, now);

    KycRequest initialRequest =
        kycRequestRepository
            .findById(kycRequestId)
            .orElseThrow(
                () -> new AccountNotFoundException("KYC request not found: " + kycRequestId));

    UUID customerId = initialRequest.getCustomerId();
    if (adminUserId.equals(customerId)) {
      throw new UnauthorizedOperationException(
          "Administrators are strictly prohibited from reviewing their own KYC request");
    }

    Wallet wallet =
        walletRepository
            .findByCustomerId(customerId)
            .orElseThrow(
                () -> new AccountNotFoundException("Wallet not found for customer: " + customerId));
    accountLockGuard.lockAccount(wallet.getAccountId());

    KycRequest kycRequest =
        kycRequestRepository
            .findById(kycRequestId)
            .orElseThrow(
                () -> new AccountNotFoundException("KYC request not found: " + kycRequestId));

    if (kycRequest.getStatus() != KycStatus.PENDING_REVIEW) {
      throw new AccountStateConflictException(
          "KYC request is not in PENDING_REVIEW state: " + kycRequest.getStatus());
    }

    String trimmedReason = rejectionReason.trim();
    kycRequest.reject(adminUserId, trimmedReason, now);
    KycRequest rejectedRequest = kycRequestRepository.saveAndFlush(kycRequest);

    auditLogger.record(
        adminUserId.toString(),
        "KycService",
        "KYC_REQUEST",
        rejectedRequest.getKycRequestId().toString(),
        "KYC_REJECTED",
        "Rejected KYC request for customer " + customerId + ": " + trimmedReason);

    return rejectedRequest;
  }

  private void verifyActiveUnblockedAdmin(UUID adminUserId, Instant now) {
    Admin admin =
        adminRepository
            .findById(adminUserId)
            .orElseThrow(() ->
                new UnauthorizedOperationException(
                    "Actor is not a registered administrator: " + adminUserId));
    if (!admin.isActive()) {
      throw new UnauthorizedOperationException("Administrator account is inactive: " + adminUserId);
    }
    User adminUser =
        userRepository
            .findById(adminUserId)
            .orElseThrow(() ->
                new UnauthorizedOperationException(
                    "Administrator user record not found: " + adminUserId));
    if (adminUser.isBlocked(now)) {
      throw new UnauthorizedOperationException("Administrator account is blocked: " + adminUserId);
    }
  }

  private void validateArtifactRef(String ref, String fieldName) {
    if (ref == null || ref.isBlank() || ref.trim().length() > MAX_ARTIFACT_REF_LENGTH) {
      throw new IllegalArgumentException(
          fieldName + " must be non-blank and at most " + MAX_ARTIFACT_REF_LENGTH + " characters");
    }
  }
}
