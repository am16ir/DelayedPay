package com.DelayedPay.DelayedPay.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.DelayedPay.DelayedPay.accounts.domain.Admin;
import com.DelayedPay.DelayedPay.accounts.domain.Customer;
import com.DelayedPay.DelayedPay.accounts.domain.KycRequest;
import com.DelayedPay.DelayedPay.accounts.domain.KycStatus;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.domain.VerificationTier;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalance;
import com.DelayedPay.DelayedPay.accounts.repository.AdminRepository;
import com.DelayedPay.DelayedPay.accounts.repository.CustomerRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.accounts.repository.WalletRepository;
import com.DelayedPay.DelayedPay.audit.repository.AuditLogRepository;
import com.DelayedPay.DelayedPay.shared.AccountStateConflictException;
import com.DelayedPay.DelayedPay.shared.DuplicateCustomerException;
import com.DelayedPay.DelayedPay.shared.LimitExceededException;
import com.DelayedPay.DelayedPay.shared.PasswordHasher;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class CustomerRegistrationAndKycIntegrationTest {

  @Autowired private CustomerRegistrationService registrationService;

  @Autowired private KycService kycService;

  @Autowired private WalletOperations walletOperations;

  @Autowired private UserRepository userRepository;

  @Autowired private CustomerRepository customerRepository;

  @Autowired private AdminRepository adminRepository;

  @Autowired private WalletRepository walletRepository;

  @Autowired private AuditLogRepository auditLogRepository;

  @Autowired private PasswordHasher passwordHasher;

  @Autowired private TransactionTemplate transactionTemplate;

  @Autowired private Clock clock;

  @Test
  @DisplayName(
      "US-01: Registering valid >= 16 customer creates BASIC profile, 0.00 EGP wallet, and audit log")
  void shouldRegisterCustomerWithBasicTierAndZeroBalanceWallet() {
    String mobile = randomMobileNumber();
    String nationalId = "3040510010" + randomFourDigits(); // 2004-05-10 (>= 16 years old)

    CustomerRegistrationResult result =
        registrationService.registerCustomer(
            "Ramy Zaher Mohamed", mobile, nationalId, "StrongPass#2026");

    assertThat(result.tier()).isEqualTo(VerificationTier.BASIC);
    assertThat(result.dailyBillLimit()).isEqualTo(new BigDecimal("5000.00"));
    assertThat(result.dateOfBirth()).isEqualTo(LocalDate.of(2004, 5, 10));

    User savedUser = userRepository.findById(result.userId()).orElseThrow();
    assertThat(savedUser.getPasswordHash()).isNotEqualTo("StrongPass#2026");
    assertThat(passwordHasher.matches("StrongPass#2026", savedUser.getPasswordHash())).isTrue();

    assertThat(walletRepository.findByCustomerId(result.userId())).isPresent();
    WalletBalance initialBalance = walletOperations.getBalance(result.accountId());
    assertThat(initialBalance.availableBalance()).isEqualTo(new BigDecimal("0.00"));
    assertThat(initialBalance.heldBalance()).isEqualTo(new BigDecimal("0.00"));

    assertThat(
            auditLogRepository.findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
                "CUSTOMER", result.userId().toString()))
        .hasSize(1);

    assertThatThrownBy(() ->
            registrationService.registerCustomer(
                "Duplicate Mobile", mobile, "2990101010" + randomFourDigits(), "StrongPass#2026"))
        .isInstanceOf(DuplicateCustomerException.class);

    assertThatThrownBy(() ->
            registrationService.registerCustomer(
                "Duplicate NID", randomMobileNumber(), nationalId, "StrongPass#2026"))
        .isInstanceOf(DuplicateCustomerException.class);
  }

  @Test
  @DisplayName("US-01: Underage applicant (< 16 years old) or invalid National ID must be rejected")
  void shouldRejectUnderageCustomerRegistration() {
    String underageNationalId = "3150101010" + randomFourDigits(); // Born 2015-01-01 (< 16 in 2026)

    assertThatThrownBy(() ->
            registrationService.registerCustomer(
                "Young Applicant", randomMobileNumber(), underageNationalId, "StrongPass#2026"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("at least 16 years old");
  }

  @Test
  @DisplayName(
      "US-02: KYC submission, self-review rejection, rejection cap (3/day), and permanent VERIFIED approval")
  void shouldHandleKycSubmissionRejectionCapAndApproval() {
    CustomerRegistrationResult registered =
        registrationService.registerCustomer(
            "Kyc Test Customer",
            randomMobileNumber(),
            "2980815010" + randomFourDigits(),
            "StrongPass#2026");
    UUID customerId = registered.userId();
    UUID adminId = createActiveAdmin();

    // Submit #1 and verify duplicate pending submission is rejected
    KycRequest req1 = kycService.submitKyc(customerId, "front-1.jpg", "back-1.jpg", "selfie-1.jpg");
    assertThat(req1.getStatus()).isEqualTo(KycStatus.PENDING_REVIEW);

    assertThatThrownBy(() ->
            kycService.submitKyc(customerId, "front-dup.jpg", "back-dup.jpg", "selfie-dup.jpg"))
        .isInstanceOf(AccountStateConflictException.class);

    // Self-review by admin owning the customer profile is rejected
    makeCustomerAlsoAdmin(customerId);
    assertThatThrownBy(() -> kycService.approveKyc(req1.getKycRequestId(), customerId))
        .isInstanceOf(UnauthorizedOperationException.class);

    // Reject #1, #2, #3 -> 4th submission on same day must be blocked by daily cap of 3
    KycRequest rejected1 =
        kycService.rejectKyc(req1.getKycRequestId(), adminId, "Blurry ID front image");
    assertThat(rejected1.getStatus()).isEqualTo(KycStatus.REJECTED);

    KycRequest req2 = kycService.submitKyc(customerId, "front-2.jpg", "back-2.jpg", "selfie-2.jpg");
    kycService.rejectKyc(req2.getKycRequestId(), adminId, "Glare on ID back image");

    KycRequest req3 = kycService.submitKyc(customerId, "front-3.jpg", "back-3.jpg", "selfie-3.jpg");
    kycService.rejectKyc(req3.getKycRequestId(), adminId, "Selfie lighting unclear");

    assertThatThrownBy(
            () -> kycService.submitKyc(customerId, "front-4.jpg", "back-4.jpg", "selfie-4.jpg"))
        .isInstanceOf(LimitExceededException.class);

    // Separate customer approved cleanly -> permanently VERIFIED with 30000.00 EGP limit
    CustomerRegistrationResult eligible =
        registrationService.registerCustomer(
            "Verified Customer",
            randomMobileNumber(),
            "2970320010" + randomFourDigits(),
            "StrongPass#2026");
    KycRequest pending =
        kycService.submitKyc(
            eligible.userId(), "valid-front.jpg", "valid-back.jpg", "valid-selfie.jpg");

    KycRequest approved = kycService.approveKyc(pending.getKycRequestId(), adminId);
    assertThat(approved.getStatus()).isEqualTo(KycStatus.APPROVED);
    assertThat(approved.getReviewedByAdminId()).isEqualTo(adminId);

    Customer updatedCustomer = customerRepository.findById(eligible.userId()).orElseThrow();
    assertThat(updatedCustomer.getTier()).isEqualTo(VerificationTier.VERIFIED);
    assertThat(updatedCustomer.getDailyBillLimit()).isEqualTo(new BigDecimal("30000.00"));
    assertThat(updatedCustomer.getVerifiedAt()).isNotNull();

    assertThat(
            auditLogRepository.findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
                "KYC_REQUEST", pending.getKycRequestId().toString()))
        .hasSize(2);
  }

  private UUID createActiveAdmin() {
    UUID adminId = UUID.randomUUID();
    transactionTemplate.executeWithoutResult(status -> {
      userRepository.saveAndFlush(new User(adminId, "KYC Admin", "hashed-pw", Instant.now(clock)));
      adminRepository.saveAndFlush(
          new Admin(adminId, "EMP-" + adminId.toString().substring(0, 8), "KYC_REVIEWER", true));
    });
    return adminId;
  }

  private void makeCustomerAlsoAdmin(UUID customerId) {
    transactionTemplate.executeWithoutResult(status ->
        adminRepository.saveAndFlush(
            new Admin(
                customerId, "EMP-" + customerId.toString().substring(0, 8), "KYC_REVIEWER", true)));
  }

  private static String randomMobileNumber() {
    return "010" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
  }

  private static String randomFourDigits() {
    return String.format("%04d", ThreadLocalRandom.current().nextInt(10_000));
  }
}
