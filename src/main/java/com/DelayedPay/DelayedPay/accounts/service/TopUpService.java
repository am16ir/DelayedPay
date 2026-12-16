package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.AccountType;
import com.DelayedPay.DelayedPay.accounts.domain.Agent;
import com.DelayedPay.DelayedPay.accounts.domain.Customer;
import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.FinancialAccount;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntry;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntryType;
import com.DelayedPay.DelayedPay.accounts.domain.PosTerminal;
import com.DelayedPay.DelayedPay.accounts.domain.TopUp;
import com.DelayedPay.DelayedPay.accounts.domain.TopUpChannel;
import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionStatus;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionType;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.domain.VerificationTier;
import com.DelayedPay.DelayedPay.accounts.domain.Wallet;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalance;
import com.DelayedPay.DelayedPay.accounts.repository.AgentRepository;
import com.DelayedPay.DelayedPay.accounts.repository.CustomerRepository;
import com.DelayedPay.DelayedPay.accounts.repository.FinancialAccountRepository;
import com.DelayedPay.DelayedPay.accounts.repository.LedgerEntryRepository;
import com.DelayedPay.DelayedPay.accounts.repository.PosTerminalRepository;
import com.DelayedPay.DelayedPay.accounts.repository.TopUpRepository;
import com.DelayedPay.DelayedPay.accounts.repository.TransactionRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.accounts.repository.WalletRepository;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.shared.AccountNotFoundException;
import com.DelayedPay.DelayedPay.shared.AccountStateConflictException;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import com.DelayedPay.DelayedPay.shared.LimitExceededException;
import com.DelayedPay.DelayedPay.shared.SimulatedCardDeclinedException;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TopUpService {

  public static final BigDecimal MIN_TOP_UP_AMOUNT = new BigDecimal("5.00");
  public static final BigDecimal BASIC_MAX_TOP_UP_AMOUNT = new BigDecimal("5000.00");
  public static final BigDecimal VERIFIED_MAX_TOP_UP_AMOUNT = new BigDecimal("10000.00");
  public static final BigDecimal ZERO_FEE = new BigDecimal("0.00");

  private static final Pattern SIXTEEN_DIGITS = Pattern.compile("^[0-9]{16}$");
  private static final Pattern EXPIRY_MM_YY = Pattern.compile("^(0[1-9]|1[0-2])/[0-9]{2}$");
  private static final Pattern THREE_DIGITS = Pattern.compile("^[0-9]{3}$");
  private static final Pattern ELEVEN_DIGITS = Pattern.compile("^[0-9]{11}$");
  private static final String DETERMINISTIC_DECLINE_SUFFIX = "0000";

  private final UserRepository userRepository;
  private final CustomerRepository customerRepository;
  private final AgentRepository agentRepository;
  private final PosTerminalRepository posTerminalRepository;
  private final FinancialAccountRepository financialAccountRepository;
  private final WalletRepository walletRepository;
  private final TransactionRepository transactionRepository;
  private final TopUpRepository topUpRepository;
  private final LedgerEntryRepository ledgerEntryRepository;
  private final AccountLockGuard accountLockGuard;
  private final WalletOperations walletOperations;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public TopUpService(
      UserRepository userRepository,
      CustomerRepository customerRepository,
      AgentRepository agentRepository,
      PosTerminalRepository posTerminalRepository,
      FinancialAccountRepository financialAccountRepository,
      WalletRepository walletRepository,
      TransactionRepository transactionRepository,
      TopUpRepository topUpRepository,
      LedgerEntryRepository ledgerEntryRepository,
      AccountLockGuard accountLockGuard,
      WalletOperations walletOperations,
      AuditLogger auditLogger,
      Clock clock) {
    this.userRepository = userRepository;
    this.customerRepository = customerRepository;
    this.agentRepository = agentRepository;
    this.posTerminalRepository = posTerminalRepository;
    this.financialAccountRepository = financialAccountRepository;
    this.walletRepository = walletRepository;
    this.transactionRepository = transactionRepository;
    this.topUpRepository = topUpRepository;
    this.ledgerEntryRepository = ledgerEntryRepository;
    this.accountLockGuard = accountLockGuard;
    this.walletOperations = walletOperations;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Transactional
  public TopUpResult topUpBySimulatedCard(
      UUID customerId,
      String idempotencyKey,
      BigDecimal amount,
      String cardNumber,
      String expiryMonthYear,
      String cvv) {
    Objects.requireNonNull(customerId, "customerId must not be null");
    validateIdempotencyKey(idempotencyKey);
    BigDecimal normalizedAmount = validateAndNormalizeMinAmount(amount);
    Instant now = Instant.now(clock);
    validateSimulatedCardDetails(cardNumber, expiryMonthYear, cvv, now);

    Wallet wallet =
        walletRepository
            .findByCustomerId(customerId)
            .orElseThrow(
                () -> new AccountNotFoundException("Wallet not found for customer: " + customerId));
    UUID accountId = wallet.getAccountId();

    accountLockGuard.lockAccount(accountId);

    Optional<Transaction> existingTransaction =
        transactionRepository.findByAccountIdAndIdempotencyKey(accountId, idempotencyKey);
    if (existingTransaction.isPresent()) {
      return buildReplayResult(existingTransaction.get(), TopUpChannel.SIMULATED_CARD);
    }

    Customer customer =
        verifyActiveUnblockedCustomerAndTierLimit(customerId, normalizedAmount, now);

    if (cardNumber.endsWith(DETERMINISTIC_DECLINE_SUFFIX)) {
      throw new SimulatedCardDeclinedException(
          "Simulated card processor declined card ending in " + cardNumber.substring(12));
    }

    String cardLast4 = cardNumber.substring(12);
    String externalAuthRef = "SIM-AUTH-" + UUID.randomUUID();

    return persistTopUp(
        accountId,
        customer.getUserId().toString(),
        null,
        TopUpChannel.SIMULATED_CARD,
        cardLast4,
        externalAuthRef,
        idempotencyKey,
        normalizedAmount,
        "TOP_UP_SIMULATED_CARD",
        "Credited "
            + normalizedAmount
            + " EGP via simulated card ending in "
            + cardLast4
            + " to wallet "
            + accountId,
        now);
  }

  @Transactional
  public TopUpResult topUpByAgentCash(
      UUID agentUserId,
      UUID posTerminalAccountId,
      String customerMobileNumber,
      String idempotencyKey,
      BigDecimal amount) {
    Objects.requireNonNull(agentUserId, "agentUserId must not be null");
    Objects.requireNonNull(posTerminalAccountId, "posTerminalAccountId must not be null");
    validateIdempotencyKey(idempotencyKey);
    if (customerMobileNumber == null || !ELEVEN_DIGITS.matcher(customerMobileNumber).matches()) {
      throw new IllegalArgumentException(
          "customerMobileNumber must be an 11-digit Egyptian mobile number");
    }
    BigDecimal normalizedAmount = validateAndNormalizeMinAmount(amount);
    Instant now = Instant.now(clock);

    verifyActiveUnblockedAgentAndTerminal(agentUserId, posTerminalAccountId, now);

    Customer customer =
        customerRepository
            .findByMobileNumber(customerMobileNumber)
            .orElseThrow(() ->
                new AccountNotFoundException(
                    "Customer not found for mobile number: " + customerMobileNumber));
    UUID customerId = customer.getUserId();

    Wallet wallet =
        walletRepository
            .findByCustomerId(customerId)
            .orElseThrow(
                () -> new AccountNotFoundException("Wallet not found for customer: " + customerId));
    UUID accountId = wallet.getAccountId();

    accountLockGuard.lockAccount(accountId);

    Optional<Transaction> existingTransaction =
        transactionRepository.findByAccountIdAndIdempotencyKey(accountId, idempotencyKey);
    if (existingTransaction.isPresent()) {
      return buildReplayResult(existingTransaction.get(), TopUpChannel.AGENT_CASH);
    }

    verifyActiveUnblockedCustomerAndTierLimit(customerId, normalizedAmount, now);

    String externalAuthRef = "CASH-IN-" + UUID.randomUUID();

    return persistTopUp(
        accountId,
        agentUserId.toString(),
        posTerminalAccountId,
        TopUpChannel.AGENT_CASH,
        null,
        externalAuthRef,
        idempotencyKey,
        normalizedAmount,
        "TOP_UP_AGENT_CASH",
        "Credited "
            + normalizedAmount
            + " EGP via agent "
            + agentUserId
            + " terminal "
            + posTerminalAccountId
            + " to customer "
            + customerId,
        now);
  }

  private TopUpResult persistTopUp(
      UUID accountId,
      String actorId,
      UUID posTerminalAccountId,
      TopUpChannel channel,
      String cardLast4,
      String externalAuthRef,
      String idempotencyKey,
      BigDecimal normalizedAmount,
      String reasonCode,
      String details,
      Instant now) {
    UUID transactionId = UUID.randomUUID();
    Transaction transaction =
        new Transaction(
            transactionId,
            accountId,
            TransactionType.TOP_UP,
            idempotencyKey,
            normalizedAmount,
            ZERO_FEE,
            normalizedAmount,
            TransactionStatus.COMPLETED,
            now);
    transactionRepository.saveAndFlush(transaction);

    TopUp topUp =
        new TopUp(transactionId, posTerminalAccountId, channel, cardLast4, externalAuthRef);
    topUpRepository.saveAndFlush(topUp);

    LedgerEntry creditEntry =
        new LedgerEntry(
            UUID.randomUUID(),
            accountId,
            transactionId,
            null,
            LedgerEntryType.TOP_UP.name(),
            EntryDirection.CREDIT,
            normalizedAmount,
            now);
    LedgerEntry savedEntry = ledgerEntryRepository.saveAndFlush(creditEntry);

    auditLogger.recordForLedgerEntry(
        actorId,
        "TopUpService",
        "LEDGER_ENTRY",
        savedEntry.getEntryId().toString(),
        savedEntry.getEntryId(),
        reasonCode,
        details);

    WalletBalance updatedBalance = walletOperations.getBalance(accountId);
    return new TopUpResult(
        transactionId,
        accountId,
        channel,
        normalizedAmount,
        ZERO_FEE,
        normalizedAmount,
        TransactionStatus.COMPLETED,
        updatedBalance.availableBalance(),
        updatedBalance.heldBalance(),
        now,
        false);
  }

  private TopUpResult buildReplayResult(Transaction existingTx, TopUpChannel expectedChannel) {
    if (existingTx.getTransactionType() != TransactionType.TOP_UP) {
      throw new AccountStateConflictException(
          "Idempotency key already bound to non-top-up transaction: "
              + existingTx.getTransactionId());
    }
    TopUp topUp =
        topUpRepository
            .findById(existingTx.getTransactionId())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Missing top_ups subtype row for transaction: "
                        + existingTx.getTransactionId()));
    if (topUp.getChannel() != expectedChannel) {
      throw new AccountStateConflictException(
          "Idempotency key already bound to channel " + topUp.getChannel());
    }
    WalletBalance currentBalance = walletOperations.getBalance(existingTx.getAccountId());
    return new TopUpResult(
        existingTx.getTransactionId(),
        existingTx.getAccountId(),
        topUp.getChannel(),
        existingTx.getPrincipalAmount(),
        existingTx.getFeeAmount(),
        existingTx.getTotalAmount(),
        existingTx.getStatus(),
        currentBalance.availableBalance(),
        currentBalance.heldBalance(),
        existingTx.getCreatedAt(),
        true);
  }

  private Customer verifyActiveUnblockedCustomerAndTierLimit(
      UUID customerId, BigDecimal normalizedAmount, Instant now) {
    User customerUser =
        userRepository
            .findById(customerId)
            .orElseThrow(() -> new AccountNotFoundException("User not found: " + customerId));
    if (customerUser.isBlocked(now)) {
      throw new UnauthorizedOperationException(
          "Customer account is blocked and cannot perform top-ups: " + customerId);
    }

    Customer customer =
        customerRepository
            .findById(customerId)
            .orElseThrow(
                () -> new AccountNotFoundException("Customer profile not found: " + customerId));

    BigDecimal maxAllowed =
        customer.getTier() == VerificationTier.VERIFIED
            ? VERIFIED_MAX_TOP_UP_AMOUNT
            : BASIC_MAX_TOP_UP_AMOUNT;

    if (normalizedAmount.compareTo(maxAllowed) > 0) {
      throw new LimitExceededException(
          "Top-up amount "
              + normalizedAmount
              + " EGP exceeds maximum single limit of "
              + maxAllowed
              + " EGP for tier "
              + customer.getTier());
    }
    return customer;
  }

  private void verifyActiveUnblockedAgentAndTerminal(
      UUID agentUserId, UUID posTerminalAccountId, Instant now) {
    User agentUser =
        userRepository
            .findById(agentUserId)
            .orElseThrow(() ->
                new UnauthorizedOperationException("Agent user account not found: " + agentUserId));
    if (agentUser.isBlocked(now)) {
      throw new UnauthorizedOperationException("Agent account is blocked: " + agentUserId);
    }

    Agent agent =
        agentRepository
            .findById(agentUserId)
            .orElseThrow(() ->
                new UnauthorizedOperationException(
                    "User is not a registered PayLink agent: " + agentUserId));
    if (!agent.isActive()) {
      throw new UnauthorizedOperationException("Agent profile is inactive: " + agentUserId);
    }

    FinancialAccount terminalAccount =
        financialAccountRepository
            .findById(posTerminalAccountId)
            .orElseThrow(() -> new AccountNotFoundException(posTerminalAccountId));
    if (terminalAccount.getAccountType() != AccountType.POS_TERMINAL) {
      throw new UnauthorizedOperationException(
          "Account is not a POS terminal: " + posTerminalAccountId);
    }

    PosTerminal terminal =
        posTerminalRepository
            .findById(posTerminalAccountId)
            .orElseThrow(() -> new AccountNotFoundException(posTerminalAccountId));
    if (!terminal.isActive()) {
      throw new UnauthorizedOperationException("POS terminal is inactive: " + posTerminalAccountId);
    }
    if (!terminal.getAgentId().equals(agentUserId)) {
      throw new UnauthorizedOperationException(
          "POS terminal " + posTerminalAccountId + " does not belong to agent " + agentUserId);
    }
  }

  private void validateIdempotencyKey(String idempotencyKey) {
    if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
      throw new IllegalArgumentException(
          "idempotencyKey must be non-blank and at most 128 characters");
    }
  }

  private BigDecimal validateAndNormalizeMinAmount(BigDecimal amount) {
    if (amount == null) {
      throw new IllegalArgumentException("amount must not be null");
    }
    if (amount.stripTrailingZeros().scale() > 2) {
      throw new IllegalArgumentException("amount must not exceed 2 decimal places: " + amount);
    }
    BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
    if (normalized.compareTo(MIN_TOP_UP_AMOUNT) < 0) {
      throw new LimitExceededException(
          "Top-up amount "
              + normalized
              + " EGP is below minimum single limit of "
              + MIN_TOP_UP_AMOUNT
              + " EGP");
    }
    return normalized;
  }

  private void validateSimulatedCardDetails(
      String cardNumber, String expiryMonthYear, String cvv, Instant now) {
    if (cardNumber == null || !SIXTEEN_DIGITS.matcher(cardNumber).matches()) {
      throw new IllegalArgumentException("Simulated card number must be exactly 16 digits");
    }
    if (expiryMonthYear == null || !EXPIRY_MM_YY.matcher(expiryMonthYear).matches()) {
      throw new IllegalArgumentException("Simulated card expiry must be in MM/YY format");
    }
    if (cvv == null || !THREE_DIGITS.matcher(cvv).matches()) {
      throw new IllegalArgumentException("Simulated card CVV must be exactly 3 digits");
    }

    int month = Integer.parseInt(expiryMonthYear.substring(0, 2));
    int year = 2000 + Integer.parseInt(expiryMonthYear.substring(3, 5));
    YearMonth cardExpiry = YearMonth.of(year, month);
    YearMonth currentMonthCairo =
        YearMonth.from(ZonedDateTime.ofInstant(now, ClockConfig.CAIRO_ZONE));
    if (cardExpiry.isBefore(currentMonthCairo)) {
      throw new IllegalArgumentException("Simulated card is expired: " + expiryMonthYear);
    }
  }
}
