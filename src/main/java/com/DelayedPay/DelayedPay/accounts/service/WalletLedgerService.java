package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.AccountType;
import com.DelayedPay.DelayedPay.accounts.domain.Admin;
import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.FinancialAccount;
import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntry;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntryType;
import com.DelayedPay.DelayedPay.accounts.domain.PaymentHold;
import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionType;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalance;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalanceCalculator;
import com.DelayedPay.DelayedPay.accounts.repository.AdminRepository;
import com.DelayedPay.DelayedPay.accounts.repository.FinancialAccountRepository;
import com.DelayedPay.DelayedPay.accounts.repository.LedgerEntryRepository;
import com.DelayedPay.DelayedPay.accounts.repository.PaymentHoldRepository;
import com.DelayedPay.DelayedPay.accounts.repository.TransactionRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.shared.AccountNotFoundException;
import com.DelayedPay.DelayedPay.shared.InsufficientBalanceException;
import com.DelayedPay.DelayedPay.shared.InvalidHoldStateException;
import com.DelayedPay.DelayedPay.shared.LedgerReversalException;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletLedgerService implements WalletOperations {

  public static final int DEFAULT_PAGE_SIZE = 20;
  public static final int MAX_PAGE_SIZE = 100;
  private static final int MONETARY_SCALE = 2;

  private final FinancialAccountRepository financialAccountRepository;
  private final LedgerEntryRepository ledgerEntryRepository;
  private final PaymentHoldRepository paymentHoldRepository;
  private final TransactionRepository transactionRepository;
  private final AdminRepository adminRepository;
  private final UserRepository userRepository;
  private final AccountLockGuard accountLockGuard;
  private final AuditLogger auditLogger;
  private final WalletBalanceCalculator balanceCalculator;
  private final Clock clock;

  @Autowired
  public WalletLedgerService(
      FinancialAccountRepository financialAccountRepository,
      LedgerEntryRepository ledgerEntryRepository,
      PaymentHoldRepository paymentHoldRepository,
      TransactionRepository transactionRepository,
      AdminRepository adminRepository,
      UserRepository userRepository,
      AccountLockGuard accountLockGuard,
      AuditLogger auditLogger,
      Clock clock) {
    this(
        financialAccountRepository,
        ledgerEntryRepository,
        paymentHoldRepository,
        transactionRepository,
        adminRepository,
        userRepository,
        accountLockGuard,
        auditLogger,
        new WalletBalanceCalculator(),
        clock);
  }

  WalletLedgerService(
      FinancialAccountRepository financialAccountRepository,
      LedgerEntryRepository ledgerEntryRepository,
      PaymentHoldRepository paymentHoldRepository,
      TransactionRepository transactionRepository,
      AdminRepository adminRepository,
      UserRepository userRepository,
      AccountLockGuard accountLockGuard,
      AuditLogger auditLogger,
      WalletBalanceCalculator balanceCalculator,
      Clock clock) {
    this.financialAccountRepository = financialAccountRepository;
    this.ledgerEntryRepository = ledgerEntryRepository;
    this.paymentHoldRepository = paymentHoldRepository;
    this.transactionRepository = transactionRepository;
    this.adminRepository = adminRepository;
    this.userRepository = userRepository;
    this.accountLockGuard = accountLockGuard;
    this.auditLogger = auditLogger;
    this.balanceCalculator = balanceCalculator;
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public WalletBalance getBalance(UUID accountId) {
    Objects.requireNonNull(accountId, "accountId must not be null");
    if (!financialAccountRepository.existsById(accountId)) {
      throw new AccountNotFoundException(accountId);
    }
    return computeBalance(accountId);
  }

  @Override
  @Transactional
  public PaymentHold holdFunds(
      UUID accountId,
      UUID billPaymentTransactionId,
      BigDecimal amount,
      String actorId,
      String actorComponent) {
    Objects.requireNonNull(accountId, "accountId must not be null");
    Objects.requireNonNull(billPaymentTransactionId, "billPaymentTransactionId must not be null");
    BigDecimal normalizedAmount = validateAndNormalizeAmount(amount, "amount", false);

    accountLockGuard.lockAccount(accountId);

    paymentHoldRepository
        .findByBillPaymentTransactionId(billPaymentTransactionId)
        .ifPresent(existing -> {
          throw new InvalidHoldStateException(
              billPaymentTransactionId,
              existing.getStatus(),
              "Payment hold already exists for bill payment transaction: "
                  + billPaymentTransactionId);
        });

    WalletBalance currentBalance = computeBalance(accountId);
    if (currentBalance.availableBalance().compareTo(normalizedAmount) < 0) {
      throw new InsufficientBalanceException(
          accountId, currentBalance.availableBalance(), normalizedAmount);
    }

    Instant now = Instant.now(clock);
    PaymentHold hold =
        new PaymentHold(
            UUID.randomUUID(),
            accountId,
            billPaymentTransactionId,
            normalizedAmount,
            HoldStatus.ACTIVE,
            now,
            null);
    PaymentHold savedHold = paymentHoldRepository.saveAndFlush(hold);

    auditLogger.recordForPaymentHold(
        actorId,
        actorComponent,
        "PAYMENT_HOLD",
        savedHold.getHoldId().toString(),
        savedHold.getHoldId(),
        "HOLD_FUNDS",
        "Placed active hold of "
            + normalizedAmount
            + " EGP on account "
            + accountId
            + " for bill payment "
            + billPaymentTransactionId);

    return savedHold;
  }

  @Override
  @Transactional
  public PaymentHold captureHold(
      UUID billPaymentTransactionId,
      BigDecimal principalAmount,
      BigDecimal feeAmount,
      String actorId,
      String actorComponent) {
    Objects.requireNonNull(billPaymentTransactionId, "billPaymentTransactionId must not be null");
    BigDecimal normalizedPrincipal =
        validateAndNormalizeAmount(principalAmount, "principalAmount", false);
    BigDecimal normalizedFee = validateAndNormalizeAmount(feeAmount, "feeAmount", true);

    PaymentHold initialHold =
        paymentHoldRepository
            .findByBillPaymentTransactionId(billPaymentTransactionId)
            .orElseThrow(() ->
                new InvalidHoldStateException(
                    billPaymentTransactionId,
                    "No payment hold found for bill payment transaction: "
                        + billPaymentTransactionId));

    UUID accountId = initialHold.getAccountId();
    accountLockGuard.lockAccount(accountId);

    PaymentHold hold =
        paymentHoldRepository
            .findByBillPaymentTransactionId(billPaymentTransactionId)
            .orElseThrow(() ->
                new InvalidHoldStateException(
                    billPaymentTransactionId,
                    "No payment hold found for bill payment transaction: "
                        + billPaymentTransactionId));

    if (hold.getStatus() != HoldStatus.ACTIVE) {
      throw new InvalidHoldStateException(
          billPaymentTransactionId,
          hold.getStatus(),
          "Cannot capture hold in state " + hold.getStatus());
    }

    BigDecimal totalCaptureAmount = normalizedPrincipal.add(normalizedFee);
    if (totalCaptureAmount.compareTo(hold.getAmount()) != 0) {
      throw new InvalidHoldStateException(
          billPaymentTransactionId,
          hold.getStatus(),
          "Captured amount ("
              + totalCaptureAmount
              + ") does not match held amount ("
              + hold.getAmount()
              + ")");
    }

    Instant now = Instant.now(clock);
    hold.capture(now);
    PaymentHold capturedHold = paymentHoldRepository.saveAndFlush(hold);

    LedgerEntry principalDebit =
        new LedgerEntry(
            UUID.randomUUID(),
            accountId,
            billPaymentTransactionId,
            null,
            LedgerEntryType.BILL_PAYMENT.name(),
            EntryDirection.DEBIT,
            normalizedPrincipal,
            now);
    LedgerEntry savedPrincipalDebit = ledgerEntryRepository.saveAndFlush(principalDebit);

    auditLogger.recordForLedgerEntry(
        actorId,
        actorComponent,
        "LEDGER_ENTRY",
        savedPrincipalDebit.getEntryId().toString(),
        savedPrincipalDebit.getEntryId(),
        "BILL_PAYMENT_DEBIT",
        "Captured hold "
            + capturedHold.getHoldId()
            + " and posted BILL_PAYMENT debit of "
            + normalizedPrincipal
            + " EGP");

    if (normalizedFee.compareTo(BigDecimal.ZERO) > 0) {
      LedgerEntry feeDebit =
          new LedgerEntry(
              UUID.randomUUID(),
              accountId,
              billPaymentTransactionId,
              null,
              LedgerEntryType.SERVICE_FEE.name(),
              EntryDirection.DEBIT,
              normalizedFee,
              now);
      LedgerEntry savedFeeDebit = ledgerEntryRepository.saveAndFlush(feeDebit);

      auditLogger.recordForLedgerEntry(
          actorId,
          actorComponent,
          "LEDGER_ENTRY",
          savedFeeDebit.getEntryId().toString(),
          savedFeeDebit.getEntryId(),
          "SERVICE_FEE_DEBIT",
          "Posted SERVICE_FEE debit of "
              + normalizedFee
              + " EGP for bill payment "
              + billPaymentTransactionId);
    }

    return capturedHold;
  }

  @Override
  @Transactional
  public PaymentHold releaseHold(
      UUID billPaymentTransactionId,
      String reasonCode,
      String details,
      String actorId,
      String actorComponent) {
    Objects.requireNonNull(billPaymentTransactionId, "billPaymentTransactionId must not be null");

    PaymentHold initialHold =
        paymentHoldRepository
            .findByBillPaymentTransactionId(billPaymentTransactionId)
            .orElseThrow(() ->
                new InvalidHoldStateException(
                    billPaymentTransactionId,
                    "No payment hold found for bill payment transaction: "
                        + billPaymentTransactionId));

    accountLockGuard.lockAccount(initialHold.getAccountId());

    PaymentHold hold =
        paymentHoldRepository
            .findByBillPaymentTransactionId(billPaymentTransactionId)
            .orElseThrow(() ->
                new InvalidHoldStateException(
                    billPaymentTransactionId,
                    "No payment hold found for bill payment transaction: "
                        + billPaymentTransactionId));

    if (hold.getStatus() != HoldStatus.ACTIVE) {
      throw new InvalidHoldStateException(
          billPaymentTransactionId,
          hold.getStatus(),
          "Cannot release hold in state " + hold.getStatus());
    }

    hold.release(Instant.now(clock));
    PaymentHold releasedHold = paymentHoldRepository.saveAndFlush(hold);

    auditLogger.record(
        actorId,
        actorComponent,
        "PAYMENT_HOLD",
        releasedHold.getHoldId().toString(),
        reasonCode,
        details);

    return releasedHold;
  }

  @Override
  @Transactional
  public Optional<LedgerEntry> creditCommission(
      UUID terminalAccountId,
      UUID billPaymentTransactionId,
      BigDecimal commissionAmount,
      String actorId,
      String actorComponent) {
    Objects.requireNonNull(terminalAccountId, "terminalAccountId must not be null");
    Objects.requireNonNull(billPaymentTransactionId, "billPaymentTransactionId must not be null");
    BigDecimal normalizedCommission =
        validateAndNormalizeAmount(commissionAmount, "commissionAmount", true);

    FinancialAccount terminalAccount = accountLockGuard.lockAccount(terminalAccountId);
    if (terminalAccount.getAccountType() != AccountType.POS_TERMINAL) {
      throw new UnauthorizedOperationException(
          "Agent commission can only be credited to POS_TERMINAL accounts, got: "
              + terminalAccount.getAccountType());
    }
    boolean alreadyCredited =
        ledgerEntryRepository.findByTransactionId(billPaymentTransactionId).stream()
            .anyMatch(entry -> LedgerEntryType.AGENT_COMMISSION.name().equals(entry.getType()));
    if (alreadyCredited) {
      throw new InvalidHoldStateException(
          billPaymentTransactionId,
          "Agent commission already credited for bill payment transaction: "
              + billPaymentTransactionId);
    }

    if (normalizedCommission.compareTo(BigDecimal.ZERO) == 0) {
      return Optional.empty();
    }

    Instant now = Instant.now(clock);
    LedgerEntry commissionEntry =
        new LedgerEntry(
            UUID.randomUUID(),
            terminalAccountId,
            billPaymentTransactionId,
            null,
            LedgerEntryType.AGENT_COMMISSION.name(),
            EntryDirection.CREDIT,
            normalizedCommission,
            now);
    LedgerEntry savedEntry = ledgerEntryRepository.saveAndFlush(commissionEntry);

    auditLogger.recordForLedgerEntry(
        actorId,
        actorComponent,
        "LEDGER_ENTRY",
        savedEntry.getEntryId().toString(),
        savedEntry.getEntryId(),
        "AGENT_COMMISSION_CREDIT",
        "Credited agent commission of "
            + normalizedCommission
            + " EGP to terminal "
            + terminalAccountId
            + " for bill payment "
            + billPaymentTransactionId);

    return Optional.of(savedEntry);
  }

  @Override
  @Transactional
  public LedgerEntry reverseEntry(UUID originalEntryId, UUID adminUserId, String reason) {
    Objects.requireNonNull(originalEntryId, "originalEntryId must not be null");
    Objects.requireNonNull(adminUserId, "adminUserId must not be null");
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("reason must not be blank");
    }

    Instant now = Instant.now(clock);
    verifyActiveAdmin(adminUserId, now);

    LedgerEntry originalEntry =
        ledgerEntryRepository
            .findById(originalEntryId)
            .orElseThrow(() ->
                new LedgerReversalException(
                    originalEntryId, "Ledger entry not found: " + originalEntryId));

    UUID accountId = originalEntry.getAccountId();
    accountLockGuard.lockAccount(accountId);

    if (ledgerEntryRepository.existsByReversalOfEntryId(originalEntryId)) {
      throw new LedgerReversalException(
          originalEntryId, "Ledger entry has already been reversed: " + originalEntryId);
    }

    EntryDirection offsettingDirection =
        switch (originalEntry.getDirection()) {
          case CREDIT -> EntryDirection.DEBIT;
          case DEBIT -> EntryDirection.CREDIT;
        };

    BigDecimal reversalAmount =
        originalEntry.getAmount().setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
    if (offsettingDirection == EntryDirection.DEBIT) {
      WalletBalance currentBalance = computeBalance(accountId);
      if (currentBalance.availableBalance().compareTo(reversalAmount) < 0) {
        throw new InsufficientBalanceException(
            accountId, currentBalance.availableBalance(), reversalAmount);
      }
    }

    LedgerEntry reversalEntry =
        new LedgerEntry(
            UUID.randomUUID(),
            accountId,
            originalEntry.getTransactionId(),
            originalEntry.getEntryId(),
            LedgerEntryType.REVERSAL.name(),
            offsettingDirection,
            reversalAmount,
            now);
    LedgerEntry savedReversal = ledgerEntryRepository.saveAndFlush(reversalEntry);

    auditLogger.recordForLedgerEntry(
        adminUserId.toString(),
        "WalletLedgerService",
        "LEDGER_ENTRY",
        savedReversal.getEntryId().toString(),
        savedReversal.getEntryId(),
        "LEDGER_REVERSAL",
        "Reversed ledger entry " + originalEntryId + ": " + reason);

    return savedReversal;
  }

  @Override
  @Transactional(readOnly = true)
  public Page<Transaction> getTransactionHistory(
      UUID accountId,
      TransactionType type,
      Instant fromInclusive,
      Instant toExclusive,
      Pageable pageable) {
    Objects.requireNonNull(accountId, "accountId must not be null");
    if (fromInclusive != null && toExclusive != null && fromInclusive.isAfter(toExclusive)) {
      throw new IllegalArgumentException("fromInclusive must not be after toExclusive");
    }
    if (!financialAccountRepository.existsById(accountId)) {
      throw new AccountNotFoundException(accountId);
    }

    Pageable normalizedPageable = normalizePageable(pageable);

    Specification<Transaction> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          predicates.add(cb.equal(root.get("accountId"), accountId));
          if (type != null) {
            predicates.add(cb.equal(root.get("transactionType"), type));
          }
          if (fromInclusive != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromInclusive));
          }
          if (toExclusive != null) {
            predicates.add(cb.lessThan(root.get("createdAt"), toExclusive));
          }
          return cb.and(predicates.toArray(new Predicate[0]));
        };

    return transactionRepository.findAll(spec, normalizedPageable);
  }

  private WalletBalance computeBalance(UUID accountId) {
    List<LedgerEntry> entries = ledgerEntryRepository.findByAccountIdOrderByCreatedAtAsc(accountId);
    List<PaymentHold> activeHolds =
        paymentHoldRepository.findByAccountIdAndStatus(accountId, HoldStatus.ACTIVE);
    return balanceCalculator.calculate(entries, activeHolds);
  }

  private void verifyActiveAdmin(UUID adminUserId, Instant now) {
    Admin admin =
        adminRepository
            .findById(adminUserId)
            .orElseThrow(() ->
                new UnauthorizedOperationException(
                    "Actor is not a registered administrator: " + adminUserId));
    if (!admin.isActive()) {
      throw new UnauthorizedOperationException("Administrator account is inactive: " + adminUserId);
    }
    User user =
        userRepository
            .findById(adminUserId)
            .orElseThrow(() ->
                new UnauthorizedOperationException(
                    "Administrator user record not found: " + adminUserId));
    if (user.isBlocked(now)) {
      throw new UnauthorizedOperationException(
          "Administrator account is currently blocked: " + adminUserId);
    }
  }

  private BigDecimal validateAndNormalizeAmount(
      BigDecimal amount, String fieldName, boolean allowZero) {
    if (amount == null) {
      throw new IllegalArgumentException(fieldName + " must not be null");
    }
    if (amount.stripTrailingZeros().scale() > MONETARY_SCALE) {
      throw new IllegalArgumentException(
          fieldName + " must not exceed " + MONETARY_SCALE + " decimal places: " + amount);
    }
    BigDecimal normalized = amount.setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
    int comparison = normalized.compareTo(BigDecimal.ZERO);
    if (allowZero ? comparison < 0 : comparison <= 0) {
      throw new IllegalArgumentException(
          fieldName
              + (allowZero
                  ? " must be greater than or equal to 0.00"
                  : " must be greater than 0.00")
              + ", got: "
              + normalized);
    }
    return normalized;
  }

  private Pageable normalizePageable(Pageable pageable) {
    if (pageable == null || pageable.isUnpaged()) {
      return PageRequest.of(0, DEFAULT_PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
    int pageSize = pageable.getPageSize();
    if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException(
          "Page size must be between 1 and " + MAX_PAGE_SIZE + ", got: " + pageSize);
    }
    Sort sort =
        pageable.getSort().isSorted()
            ? pageable.getSort()
            : Sort.by(Sort.Direction.DESC, "createdAt");
    return PageRequest.of(pageable.getPageNumber(), pageSize, sort);
  }
}
