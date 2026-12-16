package com.DelayedPay.DelayedPay.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.DelayedPay.DelayedPay.accounts.domain.AccountType;
import com.DelayedPay.DelayedPay.accounts.domain.Admin;
import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.FinancialAccount;
import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntry;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntryType;
import com.DelayedPay.DelayedPay.accounts.domain.PaymentHold;
import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionStatus;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionType;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalance;
import com.DelayedPay.DelayedPay.accounts.repository.AdminRepository;
import com.DelayedPay.DelayedPay.accounts.repository.FinancialAccountRepository;
import com.DelayedPay.DelayedPay.accounts.repository.LedgerEntryRepository;
import com.DelayedPay.DelayedPay.accounts.repository.PaymentHoldRepository;
import com.DelayedPay.DelayedPay.accounts.repository.TransactionRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.audit.domain.AuditRecord;
import com.DelayedPay.DelayedPay.audit.repository.AuditLogRepository;
import com.DelayedPay.DelayedPay.shared.InsufficientBalanceException;
import com.DelayedPay.DelayedPay.shared.InvalidHoldStateException;
import com.DelayedPay.DelayedPay.shared.LedgerReversalException;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class WalletLedgerServiceTest {

  @Autowired private WalletOperations walletOperations;

  @Autowired private FinancialAccountRepository financialAccountRepository;

  @Autowired private LedgerEntryRepository ledgerEntryRepository;

  @Autowired private PaymentHoldRepository paymentHoldRepository;

  @Autowired private TransactionRepository transactionRepository;

  @Autowired private UserRepository userRepository;

  @Autowired private AdminRepository adminRepository;

  @Autowired private AuditLogRepository auditLogRepository;

  @Autowired private TransactionTemplate transactionTemplate;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private Clock clock;

  @Test
  @DisplayName("getBalance should return 0.00 available and 0.00 held for a newly created account")
  void shouldReturnZeroBalancesForNewAccount() {
    UUID accountId = createAccount(AccountType.WALLET);

    WalletBalance balance = walletOperations.getBalance(accountId);

    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("0.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName(
      "holdFunds should reserve funds when available balance is sufficient and record audit log")
  void shouldHoldFundsAndUpdateBalances() {
    UUID accountId = createAccount(AccountType.WALLET);
    seedCreditEntry(accountId, new BigDecimal("500.00"));
    UUID billPaymentTxId =
        createBillPaymentTransaction(accountId, new BigDecimal("195.00"), new BigDecimal("5.00"));

    PaymentHold hold =
        walletOperations.holdFunds(
            accountId, billPaymentTxId, new BigDecimal("200.00"), "customer-1", "PaymentService");

    assertThat(hold.getStatus()).isEqualTo(HoldStatus.ACTIVE);
    assertThat(hold.getAmount()).isEqualTo(new BigDecimal("200.00"));

    WalletBalance balance = walletOperations.getBalance(accountId);
    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("300.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("200.00"));

    List<AuditRecord> audits =
        auditLogRepository.findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
            "PAYMENT_HOLD", hold.getHoldId().toString());
    assertThat(audits).hasSize(1);
    assertThat(audits.getFirst().getPaymentHoldId()).isEqualTo(hold.getHoldId());
    assertThat(audits.getFirst().getReasonCode()).isEqualTo("HOLD_FUNDS");
  }

  @Test
  @DisplayName(
      "holdFunds should reject request with InsufficientBalanceException when funds are insufficient")
  void shouldRejectHoldWhenAvailableBalanceIsInsufficient() {
    UUID accountId = createAccount(AccountType.WALLET);
    seedCreditEntry(accountId, new BigDecimal("100.00"));
    UUID billPaymentTxId =
        createBillPaymentTransaction(accountId, new BigDecimal("145.00"), new BigDecimal("5.00"));

    assertThatThrownBy(() ->
            walletOperations.holdFunds(
                accountId,
                billPaymentTxId,
                new BigDecimal("150.00"),
                "customer-1",
                "PaymentService"))
        .isInstanceOf(InsufficientBalanceException.class);

    WalletBalance balance = walletOperations.getBalance(accountId);
    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("100.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("0.00"));
  }

  @Test
  @DisplayName(
      "captureHold should mark hold CAPTURED and append BILL_PAYMENT and SERVICE_FEE debit entries")
  void shouldCaptureHoldAndAppendPrincipalAndFeeLedgerEntries() {
    UUID accountId = createAccount(AccountType.WALLET);
    seedCreditEntry(accountId, new BigDecimal("600.00"));
    UUID billPaymentTxId =
        createBillPaymentTransaction(accountId, new BigDecimal("240.00"), new BigDecimal("10.00"));

    walletOperations.holdFunds(
        accountId, billPaymentTxId, new BigDecimal("250.00"), "customer-1", "PaymentService");

    PaymentHold captured =
        walletOperations.captureHold(
            billPaymentTxId,
            new BigDecimal("240.00"),
            new BigDecimal("10.00"),
            "system-biller",
            "PaymentService");

    assertThat(captured.getStatus()).isEqualTo(HoldStatus.CAPTURED);
    assertThat(captured.getResolvedAt()).isNotNull();

    WalletBalance balance = walletOperations.getBalance(accountId);
    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("350.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("0.00"));

    List<LedgerEntry> txEntries = ledgerEntryRepository.findByTransactionId(billPaymentTxId);
    assertThat(txEntries).hasSize(2);
    assertThat(txEntries)
        .extracting(LedgerEntry::getType)
        .containsExactlyInAnyOrder(
            LedgerEntryType.BILL_PAYMENT.name(), LedgerEntryType.SERVICE_FEE.name());
    assertThat(txEntries).allMatch(e -> e.getDirection() == EntryDirection.DEBIT);

    assertThatThrownBy(() ->
            walletOperations.captureHold(
                billPaymentTxId,
                new BigDecimal("240.00"),
                new BigDecimal("10.00"),
                "system-biller",
                "PaymentService"))
        .isInstanceOf(InvalidHoldStateException.class);
  }

  @Test
  @DisplayName(
      "releaseHold should release active hold with zero debit ledger entries and record audit log")
  void shouldReleaseHoldWithoutPostingDebitEntries() {
    UUID accountId = createAccount(AccountType.WALLET);
    seedCreditEntry(accountId, new BigDecimal("400.00"));
    UUID billPaymentTxId =
        createBillPaymentTransaction(accountId, new BigDecimal("120.00"), new BigDecimal("0.00"));

    PaymentHold hold =
        walletOperations.holdFunds(
            accountId, billPaymentTxId, new BigDecimal("120.00"), "customer-1", "PaymentService");

    PaymentHold released =
        walletOperations.releaseHold(
            billPaymentTxId,
            "BILLER_FAILED",
            "Biller rejected subscriber account",
            "system-biller",
            "PaymentService");

    assertThat(released.getStatus()).isEqualTo(HoldStatus.RELEASED);
    assertThat(released.getResolvedAt()).isNotNull();
    assertThat(ledgerEntryRepository.findByTransactionId(billPaymentTxId)).isEmpty();

    WalletBalance balance = walletOperations.getBalance(accountId);
    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("400.00"));
    assertThat(balance.heldBalance()).isEqualTo(new BigDecimal("0.00"));

    List<AuditRecord> audits =
        auditLogRepository.findByTargetEntityTypeAndTargetEntityIdOrderByOccurredAtDesc(
            "PAYMENT_HOLD", hold.getHoldId().toString());
    assertThat(audits).hasSize(2);
    assertThat(audits.getFirst().getReasonCode()).isEqualTo("BILLER_FAILED");
  }

  @Test
  @DisplayName("creditCommission should append AGENT_COMMISSION credit only when commission > 0.00")
  void shouldCreditCommissionWhenPositiveAndSkipWhenZero() {
    UUID terminalAccountId = createAccount(AccountType.POS_TERMINAL);
    UUID billPaymentTxId =
        createBillPaymentTransaction(
            terminalAccountId, new BigDecimal("100.00"), new BigDecimal("5.00"));

    Optional<LedgerEntry> zeroResult =
        walletOperations.creditCommission(
            terminalAccountId,
            billPaymentTxId,
            new BigDecimal("0.00"),
            "agent-1",
            "PaymentService");
    assertThat(zeroResult).isEmpty();

    Optional<LedgerEntry> credited =
        walletOperations.creditCommission(
            terminalAccountId,
            billPaymentTxId,
            new BigDecimal("2.00"),
            "agent-1",
            "PaymentService");

    assertThat(credited).isPresent();
    assertThat(credited.get().getType()).isEqualTo(LedgerEntryType.AGENT_COMMISSION.name());
    assertThat(credited.get().getDirection()).isEqualTo(EntryDirection.CREDIT);
    assertThat(credited.get().getAmount()).isEqualTo(new BigDecimal("2.00"));

    WalletBalance balance = walletOperations.getBalance(terminalAccountId);
    assertThat(balance.availableBalance()).isEqualTo(new BigDecimal("2.00"));
    assertThatThrownBy(() ->
            walletOperations.creditCommission(
                terminalAccountId,
                billPaymentTxId,
                new BigDecimal("2.00"),
                "agent-1",
                "PaymentService"))
        .isInstanceOf(InvalidHoldStateException.class);
  }

  @Test
  @DisplayName(
      "reverseEntry should verify admin, prevent duplicate reversals, and enforce non-negative balance")
  void shouldReverseEntryAndEnforceGuards() {
    UUID adminId = createActiveAdmin();
    UUID nonAdminId = UUID.randomUUID();
    UUID accountId = createAccount(AccountType.WALLET);

    LedgerEntry credit1 = seedCreditEntry(accountId, new BigDecimal("300.00"));
    LedgerEntry credit2 = seedCreditEntry(accountId, new BigDecimal("100.00"));

    assertThatThrownBy(
            () -> walletOperations.reverseEntry(credit2.getEntryId(), nonAdminId, "Unauthorized"))
        .isInstanceOf(UnauthorizedOperationException.class);

    LedgerEntry reversal =
        walletOperations.reverseEntry(credit2.getEntryId(), adminId, "Duplicate top-up adjustment");

    assertThat(reversal.getReversalOfEntryId()).isEqualTo(credit2.getEntryId());
    assertThat(reversal.getType()).isEqualTo(LedgerEntryType.REVERSAL.name());
    assertThat(reversal.getDirection()).isEqualTo(EntryDirection.DEBIT);
    assertThat(reversal.getAmount()).isEqualTo(new BigDecimal("100.00"));
    assertThat(walletOperations.getBalance(accountId).availableBalance())
        .isEqualTo(new BigDecimal("300.00"));

    assertThatThrownBy(() ->
            walletOperations.reverseEntry(credit2.getEntryId(), adminId, "Second reversal attempt"))
        .isInstanceOf(LedgerReversalException.class);

    UUID billTxId =
        createBillPaymentTransaction(accountId, new BigDecimal("250.00"), new BigDecimal("0.00"));
    walletOperations.holdFunds(
        accountId, billTxId, new BigDecimal("250.00"), "customer-1", "PaymentService");

    assertThatThrownBy(() ->
            walletOperations.reverseEntry(
                credit1.getEntryId(), adminId, "Would drive balance negative"))
        .isInstanceOf(InsufficientBalanceException.class);
  }

  @Test
  @DisplayName("PostgreSQL trigger must block UPDATE and DELETE on ledger_entries")
  void shouldBlockUpdateAndDeleteOnLedgerEntriesViaTrigger() {
    UUID accountId = createAccount(AccountType.WALLET);
    LedgerEntry entry = seedCreditEntry(accountId, new BigDecimal("150.00"));
    UUID entryId = entry.getEntryId();

    assertThatThrownBy(() ->
            jdbcTemplate.update(
                "UPDATE ledger_entries SET amount = 999.99 WHERE entry_id = ?", entryId))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("Table ledger_entries is append-only");

    assertThatThrownBy(
            () -> jdbcTemplate.update("DELETE FROM ledger_entries WHERE entry_id = ?", entryId))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("Table ledger_entries is append-only");
  }

  @Test
  @DisplayName("getTransactionHistory should filter by type and date range with pagination")
  void shouldFilterAndPaginateTransactionHistory() {
    UUID accountId = createAccount(AccountType.WALLET);
    Instant baseTime = Instant.parse("2026-12-15T10:00:00Z");

    persistTransaction(accountId, TransactionType.TOP_UP, new BigDecimal("500.00"), baseTime);
    persistTransaction(
        accountId,
        TransactionType.BILL_PAYMENT,
        new BigDecimal("120.00"),
        baseTime.plus(1, ChronoUnit.HOURS));
    persistTransaction(
        accountId,
        TransactionType.BILL_PAYMENT,
        new BigDecimal("80.00"),
        baseTime.plus(2, ChronoUnit.HOURS));

    Page<Transaction> allPage =
        walletOperations.getTransactionHistory(accountId, null, null, null, PageRequest.of(0, 2));
    assertThat(allPage.getTotalElements()).isEqualTo(3);
    assertThat(allPage.getContent()).hasSize(2);
    assertThat(allPage.getContent().getFirst().getPrincipalAmount())
        .isEqualTo(new BigDecimal("80.00"));

    Page<Transaction> filteredBillPayments =
        walletOperations.getTransactionHistory(
            accountId,
            TransactionType.BILL_PAYMENT,
            baseTime.plus(30, ChronoUnit.MINUTES),
            baseTime.plus(90, ChronoUnit.MINUTES),
            PageRequest.of(0, 20));
    assertThat(filteredBillPayments.getTotalElements()).isEqualTo(1);
    assertThat(filteredBillPayments.getContent().getFirst().getPrincipalAmount())
        .isEqualTo(new BigDecimal("120.00"));

    assertThatThrownBy(() ->
            walletOperations.getTransactionHistory(
                accountId, null, null, null, PageRequest.of(0, 101)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private UUID createAccount(AccountType accountType) {
    UUID accountId = UUID.randomUUID();
    transactionTemplate.executeWithoutResult(status ->
        financialAccountRepository.saveAndFlush(
            new FinancialAccount(accountId, accountType, Instant.now(clock))));
    return accountId;
  }

  private UUID createActiveAdmin() {
    UUID adminId = UUID.randomUUID();
    transactionTemplate.executeWithoutResult(status -> {
      userRepository.saveAndFlush(
          new User(adminId, "Compliance Admin", "hashed-pw", Instant.now(clock)));
      adminRepository.saveAndFlush(
          new Admin(adminId, "EMP-" + adminId.toString().substring(0, 8), "SUPPORT", true));
    });
    return adminId;
  }

  private LedgerEntry seedCreditEntry(UUID accountId, BigDecimal amount) {
    UUID txId = persistTransaction(accountId, TransactionType.TOP_UP, amount, Instant.now(clock));
    LedgerEntry entry =
        new LedgerEntry(
            UUID.randomUUID(),
            accountId,
            txId,
            null,
            LedgerEntryType.TOP_UP.name(),
            EntryDirection.CREDIT,
            amount,
            Instant.now(clock));
    return transactionTemplate.execute(status -> ledgerEntryRepository.saveAndFlush(entry));
  }

  private UUID persistTransaction(
      UUID accountId, TransactionType type, BigDecimal principal, Instant createdAt) {
    UUID txId = UUID.randomUUID();
    Transaction tx =
        new Transaction(
            txId,
            accountId,
            type,
            "idem-" + txId,
            principal,
            BigDecimal.ZERO.setScale(2),
            principal,
            TransactionStatus.COMPLETED,
            createdAt);
    transactionTemplate.executeWithoutResult(status -> transactionRepository.saveAndFlush(tx));
    return txId;
  }

  private UUID createBillPaymentTransaction(UUID accountId, BigDecimal principal, BigDecimal fee) {
    UUID txId = UUID.randomUUID();
    UUID billerId = UUID.randomUUID();
    BigDecimal total = principal.add(fee);
    transactionTemplate.executeWithoutResult(status -> {
      transactionRepository.saveAndFlush(
          new Transaction(
              txId,
              accountId,
              TransactionType.BILL_PAYMENT,
              "idem-" + txId,
              principal,
              fee,
              total,
              TransactionStatus.IN_PROGRESS,
              Instant.now(clock)));
      jdbcTemplate.update(
          "INSERT INTO billers (biller_id, code, name, category, api_version, is_active) VALUES (?, ?, ?, ?, ?, ?)",
          billerId,
          "BLR-" + billerId.toString().substring(0, 8),
          "Test Electricity Co",
          "ELECTRICITY",
          "v1",
          true);
      jdbcTemplate.update(
          "INSERT INTO bill_payments (transaction_id, biller_id, payment_reference, bill_ref, subscriber_account, state, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
          txId,
          billerId,
          "PAY-" + txId.toString().substring(0, 8),
          "BILL-REF-001",
          "SUB-100200",
          "FUNDS_HELD",
          java.sql.Timestamp.from(Instant.now(clock)));
    });
    return txId;
  }
}
