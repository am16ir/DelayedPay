package com.DelayedPay.DelayedPay.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AccountsDomainModelTest {

  @Test
  @DisplayName(
      "User constructors, getters, and block mutators should evaluate blocked state accurately")
  void shouldManageUserStateAndBlockFlags() {
    UUID userId = UUID.randomUUID();
    Instant createdAt = Instant.parse("2026-12-13T10:00:00Z");
    Instant now = Instant.parse("2026-12-13T10:05:00Z");

    User user = new User(userId, "Ramy Zaher", "hashed-secret", createdAt);

    assertThat(user.getUserId()).isEqualTo(userId);
    assertThat(user.getFullName()).isEqualTo("Ramy Zaher");
    assertThat(user.getPasswordHash()).isEqualTo("hashed-secret");
    assertThat(user.isManuallyBlocked()).isFalse();
    assertThat(user.getVelocityBlockedUntil()).isNull();
    assertThat(user.getCreatedAt()).isEqualTo(createdAt);
    assertThat(user.isBlocked(now)).isFalse();

    Instant velocityExpiry = Instant.parse("2026-12-13T10:15:00Z");
    user.setVelocityBlockedUntil(velocityExpiry);
    assertThat(user.getVelocityBlockedUntil()).isEqualTo(velocityExpiry);
    assertThat(user.isBlocked(now)).isTrue();
    assertThat(user.isBlocked(Instant.parse("2026-12-13T10:20:00Z"))).isFalse();

    user.setVelocityBlockedUntil(null);
    user.setManuallyBlocked(true);
    assertThat(user.isManuallyBlocked()).isTrue();
    assertThat(user.isBlocked(now)).isTrue();
  }

  @Test
  @DisplayName(
      "Customer defaults to BASIC tier with 5000.00 limit and upgrades cleanly to VERIFIED")
  void shouldInitializeAndUpgradeCustomer() {
    UUID userId = UUID.randomUUID();
    LocalDate dob = LocalDate.of(2005, 6, 15);
    Customer customer = new Customer(userId, "01012345678", "30506150101234", dob);

    assertThat(customer.getUserId()).isEqualTo(userId);
    assertThat(customer.getMobileNumber()).isEqualTo("01012345678");
    assertThat(customer.getNationalId()).isEqualTo("30506150101234");
    assertThat(customer.getDateOfBirth()).isEqualTo(dob);
    assertThat(customer.getTier()).isEqualTo(VerificationTier.BASIC);
    assertThat(customer.getDailyBillLimit()).isEqualTo(new BigDecimal("5000.00"));
    assertThat(customer.getVerifiedAt()).isNull();

    Instant verifiedAt = Instant.parse("2026-12-13T12:00:00Z");
    customer.upgradeToVerified(new BigDecimal("30000.00"), verifiedAt);

    assertThat(customer.getTier()).isEqualTo(VerificationTier.VERIFIED);
    assertThat(customer.getDailyBillLimit()).isEqualTo(new BigDecimal("30000.00"));
    assertThat(customer.getVerifiedAt()).isEqualTo(verifiedAt);

    customer.setTier(VerificationTier.BASIC);
    customer.setDailyBillLimit(new BigDecimal("5000.00"));
    customer.setVerifiedAt(null);
    assertThat(customer.getTier()).isEqualTo(VerificationTier.BASIC);
    assertThat(customer.getDailyBillLimit()).isEqualTo(new BigDecimal("5000.00"));
    assertThat(customer.getVerifiedAt()).isNull();
  }

  @Test
  @DisplayName("Agent and Admin constructors, getters, and status mutators should preserve state")
  void shouldManageAgentAndAdminEntities() {
    UUID agentId = UUID.randomUUID();
    Agent agent = new Agent(agentId, "AGT-101", "Cairo Express Store", true);

    assertThat(agent.getUserId()).isEqualTo(agentId);
    assertThat(agent.getAgentCode()).isEqualTo("AGT-101");
    assertThat(agent.getBusinessName()).isEqualTo("Cairo Express Store");
    assertThat(agent.isActive()).isTrue();
    agent.setActive(false);
    assertThat(agent.isActive()).isFalse();

    UUID adminId = UUID.randomUUID();
    Admin admin = new Admin(adminId, "EMP-007", "KYC_REVIEWER", true);

    assertThat(admin.getUserId()).isEqualTo(adminId);
    assertThat(admin.getEmployeeCode()).isEqualTo("EMP-007");
    assertThat(admin.getRoleScope()).isEqualTo("KYC_REVIEWER");
    assertThat(admin.isActive()).isTrue();
    admin.setRoleScope("SUPER_ADMIN");
    admin.setActive(false);
    assertThat(admin.getRoleScope()).isEqualTo("SUPER_ADMIN");
    assertThat(admin.isActive()).isFalse();
  }

  @Test
  @DisplayName("AccountBlock and KycRequest should preserve fields and transition review states")
  void shouldManageAccountBlockAndKycRequestLifecycle() {
    UUID blockId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();
    Instant createdAt = Instant.parse("2026-12-13T11:00:00Z");
    Instant expiresAt = Instant.parse("2026-12-13T11:15:00Z");

    AccountBlock block =
        new AccountBlock(
            blockId,
            userId,
            BlockType.VELOCITY,
            "Exceeded 5 attempts in 60s",
            createdAt,
            expiresAt,
            "VelocityCheck");

    assertThat(block.getBlockId()).isEqualTo(blockId);
    assertThat(block.getUserId()).isEqualTo(userId);
    assertThat(block.getType()).isEqualTo(BlockType.VELOCITY);
    assertThat(block.getReason()).isEqualTo("Exceeded 5 attempts in 60s");
    assertThat(block.getCreatedAt()).isEqualTo(createdAt);
    assertThat(block.getExpiresAt()).isEqualTo(expiresAt);
    assertThat(block.getCreatedBy()).isEqualTo("VelocityCheck");
    block.setExpiresAt(null);
    assertThat(block.getExpiresAt()).isNull();

    UUID kycId = UUID.randomUUID();
    UUID adminId = UUID.randomUUID();
    Instant submittedAt = Instant.parse("2026-12-13T11:30:00Z");
    Instant reviewedAt = Instant.parse("2026-12-13T11:45:00Z");

    KycRequest kycRequest =
        new KycRequest(kycId, userId, "front-ref", "back-ref", "selfie-ref", submittedAt);

    assertThat(kycRequest.getKycRequestId()).isEqualTo(kycId);
    assertThat(kycRequest.getCustomerId()).isEqualTo(userId);
    assertThat(kycRequest.getNationalIdFrontRef()).isEqualTo("front-ref");
    assertThat(kycRequest.getNationalIdBackRef()).isEqualTo("back-ref");
    assertThat(kycRequest.getLiveSelfieRef()).isEqualTo("selfie-ref");
    assertThat(kycRequest.getStatus()).isEqualTo(KycStatus.PENDING_REVIEW);
    assertThat(kycRequest.getSubmittedAt()).isEqualTo(submittedAt);
    assertThat(kycRequest.getReviewedByAdminId()).isNull();
    assertThat(kycRequest.getReviewedAt()).isNull();

    kycRequest.reject(adminId, "Blurry national ID back", reviewedAt);
    assertThat(kycRequest.getReviewedByAdminId()).isEqualTo(adminId);
    assertThat(kycRequest.getStatus()).isEqualTo(KycStatus.REJECTED);
    assertThat(kycRequest.getRejectionReason()).isEqualTo("Blurry national ID back");
    assertThat(kycRequest.getReviewedAt()).isEqualTo(reviewedAt);

    kycRequest.approve(adminId, reviewedAt);
    assertThat(kycRequest.getStatus()).isEqualTo(KycStatus.APPROVED);
    assertThat(kycRequest.getRejectionReason()).isNull();
  }

  @Test
  @DisplayName(
      "FinancialAccount, Wallet, PosTerminal, Transaction, and TopUp should preserve values")
  void shouldManageAccountsTransactionsAndTopUps() {
    UUID accountId = UUID.randomUUID();
    UUID walletId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    Instant now = Instant.parse("2026-12-13T13:00:00Z");

    FinancialAccount account = new FinancialAccount(accountId, AccountType.WALLET, now);
    assertThat(account.getAccountId()).isEqualTo(accountId);
    assertThat(account.getAccountType()).isEqualTo(AccountType.WALLET);
    assertThat(account.getCurrency()).isEqualTo("EGP");
    assertThat(account.getCreatedAt()).isEqualTo(now);

    Wallet wallet = new Wallet(accountId, walletId, customerId);
    assertThat(wallet.getAccountId()).isEqualTo(accountId);
    assertThat(wallet.getWalletId()).isEqualTo(walletId);
    assertThat(wallet.getCustomerId()).isEqualTo(customerId);

    UUID terminalAccountId = UUID.randomUUID();
    UUID terminalId = UUID.randomUUID();
    UUID agentId = UUID.randomUUID();
    PosTerminal terminal =
        new PosTerminal(
            terminalAccountId,
            terminalId,
            agentId,
            "SN-2026-9988",
            new BigDecimal("50000.00"),
            true);
    assertThat(terminal.getAccountId()).isEqualTo(terminalAccountId);
    assertThat(terminal.getTerminalId()).isEqualTo(terminalId);
    assertThat(terminal.getAgentId()).isEqualTo(agentId);
    assertThat(terminal.getSerialNumber()).isEqualTo("SN-2026-9988");
    assertThat(terminal.getDailyBillLimit()).isEqualTo(new BigDecimal("50000.00"));
    assertThat(terminal.isActive()).isTrue();
    terminal.setDailyBillLimit(new BigDecimal("75000.00"));
    terminal.setActive(false);
    assertThat(terminal.getDailyBillLimit()).isEqualTo(new BigDecimal("75000.00"));
    assertThat(terminal.isActive()).isFalse();

    UUID txId = UUID.randomUUID();
    Transaction transaction =
        new Transaction(
            txId,
            accountId,
            TransactionType.TOP_UP,
            "idem-key-001",
            new BigDecimal("200.00"),
            new BigDecimal("0.00"),
            new BigDecimal("200.00"),
            TransactionStatus.INITIATED,
            now);

    assertThat(transaction.getTransactionId()).isEqualTo(txId);
    assertThat(transaction.getAccountId()).isEqualTo(accountId);
    assertThat(transaction.getTransactionType()).isEqualTo(TransactionType.TOP_UP);
    assertThat(transaction.getIdempotencyKey()).isEqualTo("idem-key-001");
    assertThat(transaction.getPrincipalAmount()).isEqualTo(new BigDecimal("200.00"));
    assertThat(transaction.getFeeAmount()).isEqualTo(new BigDecimal("0.00"));
    assertThat(transaction.getTotalAmount()).isEqualTo(new BigDecimal("200.00"));
    assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.INITIATED);
    assertThat(transaction.getCreatedAt()).isEqualTo(now);
    transaction.setStatus(TransactionStatus.COMPLETED);
    assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.COMPLETED);

    TopUp cardTopUp = new TopUp(txId, null, TopUpChannel.SIMULATED_CARD, "4242", "AUTH-987654");
    assertThat(cardTopUp.getTransactionId()).isEqualTo(txId);
    assertThat(cardTopUp.getPosTerminalAccountId()).isNull();
    assertThat(cardTopUp.getChannel()).isEqualTo(TopUpChannel.SIMULATED_CARD);
    assertThat(cardTopUp.getCardLast4()).isEqualTo("4242");
    assertThat(cardTopUp.getExternalAuthRef()).isEqualTo("AUTH-987654");
    assertThat(LedgerEntryType.TOP_UP.name()).isEqualTo("TOP_UP");
  }
}
