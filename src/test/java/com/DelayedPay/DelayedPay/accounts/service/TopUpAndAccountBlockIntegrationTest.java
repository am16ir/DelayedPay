package com.DelayedPay.DelayedPay.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.DelayedPay.DelayedPay.accounts.domain.AccountBlock;
import com.DelayedPay.DelayedPay.accounts.domain.AccountType;
import com.DelayedPay.DelayedPay.accounts.domain.Admin;
import com.DelayedPay.DelayedPay.accounts.domain.Agent;
import com.DelayedPay.DelayedPay.accounts.domain.BlockType;
import com.DelayedPay.DelayedPay.accounts.domain.FinancialAccount;
import com.DelayedPay.DelayedPay.accounts.domain.KycRequest;
import com.DelayedPay.DelayedPay.accounts.domain.PosTerminal;
import com.DelayedPay.DelayedPay.accounts.domain.TopUpChannel;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.repository.AdminRepository;
import com.DelayedPay.DelayedPay.accounts.repository.AgentRepository;
import com.DelayedPay.DelayedPay.accounts.repository.FinancialAccountRepository;
import com.DelayedPay.DelayedPay.accounts.repository.LedgerEntryRepository;
import com.DelayedPay.DelayedPay.accounts.repository.PosTerminalRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.audit.repository.AuditLogRepository;
import com.DelayedPay.DelayedPay.shared.AccountStateConflictException;
import com.DelayedPay.DelayedPay.shared.LimitExceededException;
import com.DelayedPay.DelayedPay.shared.SimulatedCardDeclinedException;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class TopUpAndAccountBlockIntegrationTest {

  @Autowired private CustomerRegistrationService registrationService;

  @Autowired private TopUpService topUpService;

  @Autowired private KycService kycService;

  @Autowired private AccountBlockService accountBlockService;

  @Autowired private WalletOperations walletOperations;

  @Autowired private UserRepository userRepository;

  @Autowired private AgentRepository agentRepository;

  @Autowired private AdminRepository adminRepository;

  @Autowired private FinancialAccountRepository financialAccountRepository;

  @Autowired private PosTerminalRepository posTerminalRepository;

  @Autowired private LedgerEntryRepository ledgerEntryRepository;

  @Autowired private AuditLogRepository auditLogRepository;

  @Autowired private TransactionTemplate transactionTemplate;

  @Autowired private Clock clock;

  @Test
  @DisplayName(
      "US-04: Simulated card top-up enforces limits, idempotency replay, decline, and ledger credit")
  void shouldProcessSimulatedCardTopUpWithIdempotencyAndLimits() {
    CustomerRegistrationResult customer =
        registrationService.registerCustomer(
            "Card TopUp Customer",
            randomMobileNumber(),
            "2960412010" + randomFourDigits(),
            "StrongPass#2026");

    // Below 5.00 EGP minimum
    assertThatThrownBy(() ->
            topUpService.topUpBySimulatedCard(
                customer.userId(),
                "idem-min",
                new BigDecimal("4.99"),
                "4242424242424242",
                "12/29",
                "123"))
        .isInstanceOf(LimitExceededException.class);

    // Above 5000.00 EGP BASIC tier max
    assertThatThrownBy(() ->
            topUpService.topUpBySimulatedCard(
                customer.userId(),
                "idem-max-basic",
                new BigDecimal("5000.01"),
                "4242424242424242",
                "12/29",
                "123"))
        .isInstanceOf(LimitExceededException.class);

    // Deterministic simulated card decline (ending in 0000)
    assertThatThrownBy(() ->
            topUpService.topUpBySimulatedCard(
                customer.userId(),
                "idem-decline",
                new BigDecimal("100.00"),
                "4242424242420000",
                "12/29",
                "123"))
        .isInstanceOf(SimulatedCardDeclinedException.class);

    // Valid simulated card top-up + idempotency retry
    TopUpResult first =
        topUpService.topUpBySimulatedCard(
            customer.userId(),
            "idem-card-1",
            new BigDecimal("750.50"),
            "4242424242424242",
            "12/29",
            "123");
    assertThat(first.channel()).isEqualTo(TopUpChannel.SIMULATED_CARD);
    assertThat(first.feeAmount()).isEqualTo(new BigDecimal("0.00"));
    assertThat(first.availableBalance()).isEqualTo(new BigDecimal("750.50"));
    assertThat(first.idempotentReplay()).isFalse();

    TopUpResult replay =
        topUpService.topUpBySimulatedCard(
            customer.userId(),
            "idem-card-1",
            new BigDecimal("750.50"),
            "4242424242424242",
            "12/29",
            "123");
    assertThat(replay.transactionId()).isEqualTo(first.transactionId());
    assertThat(replay.idempotentReplay()).isTrue();
    assertThat(ledgerEntryRepository.findByAccountIdOrderByCreatedAtAsc(customer.accountId()))
        .hasSize(1);

    // Upgrade to VERIFIED -> allows up to 10000.00 EGP single top-up
    UUID adminId = createActiveAdmin();
    KycRequest kyc = kycService.submitKyc(customer.userId(), "front.jpg", "back.jpg", "selfie.jpg");
    kycService.approveKyc(kyc.getKycRequestId(), adminId);

    TopUpResult verifiedTopUp =
        topUpService.topUpBySimulatedCard(
            customer.userId(),
            "idem-card-2",
            new BigDecimal("10000.00"),
            "4242424242424242",
            "12/29",
            "123");
    assertThat(verifiedTopUp.availableBalance()).isEqualTo(new BigDecimal("10750.50"));
  }

  @Test
  @DisplayName("US-05: Agent cash top-up credits customer wallet without deducting terminal float")
  void shouldProcessAgentCashTopUpWithoutDeductingTerminalFloat() {
    CustomerRegistrationResult customer =
        registrationService.registerCustomer(
            "Cash TopUp Customer",
            randomMobileNumber(),
            "2950719010" + randomFourDigits(),
            "StrongPass#2026");
    AgentTerminalFixture fixture = createActiveAgentAndTerminal();

    TopUpResult cashResult =
        topUpService.topUpByAgentCash(
            fixture.agentId(),
            fixture.terminalAccountId(),
            customer.mobileNumber(),
            "idem-cash-1",
            new BigDecimal("1200.00"));

    assertThat(cashResult.channel()).isEqualTo(TopUpChannel.AGENT_CASH);
    assertThat(cashResult.feeAmount()).isEqualTo(new BigDecimal("0.00"));
    assertThat(cashResult.availableBalance()).isEqualTo(new BigDecimal("1200.00"));
    assertThat(walletOperations.getBalance(fixture.terminalAccountId()).availableBalance())
        .isEqualTo(new BigDecimal("0.00"));

    TopUpResult cashReplay =
        topUpService.topUpByAgentCash(
            fixture.agentId(),
            fixture.terminalAccountId(),
            customer.mobileNumber(),
            "idem-cash-1",
            new BigDecimal("1200.00"));
    assertThat(cashReplay.transactionId()).isEqualTo(cashResult.transactionId());
    assertThat(cashReplay.idempotentReplay()).isTrue();
  }

  @Test
  @DisplayName(
      "US-21: Manual block and unblock enforce role rules, reason length, 409 conflicts, and audit logs")
  void shouldManageManualAccountBlockAndUnblock() {
    UUID adminId = createActiveAdmin();
    UUID otherAdminId = createActiveAdmin();
    CustomerRegistrationResult customer =
        registrationService.registerCustomer(
            "Block Target Customer",
            randomMobileNumber(),
            "2941103010" + randomFourDigits(),
            "StrongPass#2026");

    // Admin targets are disallowed
    assertThatThrownBy(() ->
            accountBlockService.blockManually(
                otherAdminId, adminId, "Attempting to block another admin"))
        .isInstanceOf(UnauthorizedOperationException.class);

    // Reason shorter than 10 chars is rejected
    assertThatThrownBy(
            () -> accountBlockService.blockManually(customer.userId(), adminId, "Too short"))
        .isInstanceOf(IllegalArgumentException.class);

    // Unblocking an already active user throws 409 conflict
    assertThatThrownBy(() ->
            accountBlockService.unblock(
                customer.userId(), adminId, "Attempting to unblock active user"))
        .isInstanceOf(AccountStateConflictException.class);

    // Valid manual block succeeds and prevents top-ups
    AccountBlock block =
        accountBlockService.blockManually(
            customer.userId(), adminId, "Suspicious repeated failed verification attempts");
    assertThat(block.getType()).isEqualTo(BlockType.MANUAL);
    assertThat(userRepository.findById(customer.userId()).orElseThrow().isManuallyBlocked())
        .isTrue();

    assertThatThrownBy(() ->
            topUpService.topUpBySimulatedCard(
                customer.userId(),
                "idem-blocked",
                new BigDecimal("100.00"),
                "4242424242424242",
                "12/29",
                "123"))
        .isInstanceOf(UnauthorizedOperationException.class);

    // Second manual block throws 409 conflict
    assertThatThrownBy(() ->
            accountBlockService.blockManually(
                customer.userId(), adminId, "Duplicate manual block request"))
        .isInstanceOf(AccountStateConflictException.class);

    // Set an active velocity block too, then verify unblock clears BOTH flags
    transactionTemplate.executeWithoutResult(status -> {
      User u = userRepository.findById(customer.userId()).orElseThrow();
      u.setVelocityBlockedUntil(Instant.now(clock).plus(15, ChronoUnit.MINUTES));
      userRepository.saveAndFlush(u);
    });

    User unblocked =
        accountBlockService.unblock(
            customer.userId(), adminId, "Verified customer identity with compliance team");
    assertThat(unblocked.isManuallyBlocked()).isFalse();
    assertThat(unblocked.getVelocityBlockedUntil()).isNull();

    assertThat(
            auditLogRepository.findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
                "USER", customer.userId().toString()))
        .hasSize(2);
  }

  private UUID createActiveAdmin() {
    UUID adminId = UUID.randomUUID();
    transactionTemplate.executeWithoutResult(status -> {
      userRepository.saveAndFlush(
          new User(adminId, "Operations Admin", "hashed-pw", Instant.now(clock)));
      adminRepository.saveAndFlush(
          new Admin(adminId, "EMP-" + adminId.toString().substring(0, 8), "SUPER_ADMIN", true));
    });
    return adminId;
  }

  private AgentTerminalFixture createActiveAgentAndTerminal() {
    UUID agentId = UUID.randomUUID();
    UUID terminalAccountId = UUID.randomUUID();
    UUID terminalId = UUID.randomUUID();
    transactionTemplate.executeWithoutResult(status -> {
      userRepository.saveAndFlush(
          new User(agentId, "Cash Partner Agent", "hashed-pw", Instant.now(clock)));
      agentRepository.saveAndFlush(
          new Agent(agentId, "AGT-" + agentId.toString().substring(0, 8), "Giza Retail Hub", true));
      financialAccountRepository.saveAndFlush(
          new FinancialAccount(terminalAccountId, AccountType.POS_TERMINAL, Instant.now(clock)));
      posTerminalRepository.saveAndFlush(
          new PosTerminal(
              terminalAccountId,
              terminalId,
              agentId,
              "SN-" + terminalId.toString().substring(0, 8),
              new BigDecimal("50000.00"),
              true));
    });
    return new AgentTerminalFixture(agentId, terminalAccountId);
  }

  private record AgentTerminalFixture(UUID agentId, UUID terminalAccountId) {}

  private static String randomMobileNumber() {
    return "010" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
  }

  private static String randomFourDigits() {
    return String.format("%04d", ThreadLocalRandom.current().nextInt(10_000));
  }
}
