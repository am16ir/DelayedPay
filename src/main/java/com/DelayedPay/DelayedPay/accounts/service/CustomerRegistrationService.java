package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.AccountType;
import com.DelayedPay.DelayedPay.accounts.domain.Customer;
import com.DelayedPay.DelayedPay.accounts.domain.FinancialAccount;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.domain.VerificationTier;
import com.DelayedPay.DelayedPay.accounts.domain.Wallet;
import com.DelayedPay.DelayedPay.accounts.repository.CustomerRepository;
import com.DelayedPay.DelayedPay.accounts.repository.FinancialAccountRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.accounts.repository.WalletRepository;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import com.DelayedPay.DelayedPay.shared.DuplicateCustomerException;
import com.DelayedPay.DelayedPay.shared.PasswordHasher;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerRegistrationService {

  public static final BigDecimal BASIC_DAILY_BILL_LIMIT = new BigDecimal("5000.00");
  private static final Pattern ELEVEN_DIGITS = Pattern.compile("^[0-9]{11}$");
  private static final int MIN_PASSWORD_LENGTH = 8;

  private final UserRepository userRepository;
  private final CustomerRepository customerRepository;
  private final FinancialAccountRepository financialAccountRepository;
  private final WalletRepository walletRepository;
  private final PasswordHasher passwordHasher;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public CustomerRegistrationService(
      UserRepository userRepository,
      CustomerRepository customerRepository,
      FinancialAccountRepository financialAccountRepository,
      WalletRepository walletRepository,
      PasswordHasher passwordHasher,
      AuditLogger auditLogger,
      Clock clock) {
    this.userRepository = userRepository;
    this.customerRepository = customerRepository;
    this.financialAccountRepository = financialAccountRepository;
    this.walletRepository = walletRepository;
    this.passwordHasher = passwordHasher;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Transactional
  public CustomerRegistrationResult registerCustomer(
      String fullName, String mobileNumber, String nationalId, String rawPassword) {
    if (fullName == null || fullName.isBlank() || fullName.trim().length() > 255) {
      throw new IllegalArgumentException("fullName must be between 1 and 255 characters");
    }
    if (mobileNumber == null || !ELEVEN_DIGITS.matcher(mobileNumber).matches()) {
      throw new IllegalArgumentException("mobileNumber must be an 11-digit Egyptian mobile number");
    }
    if (rawPassword == null
        || rawPassword.isBlank()
        || rawPassword.length() < MIN_PASSWORD_LENGTH) {
      throw new IllegalArgumentException(
          "password must be at least " + MIN_PASSWORD_LENGTH + " characters");
    }

    Instant now = Instant.now(clock);
    LocalDate registrationDateCairo =
        ZonedDateTime.ofInstant(now, ClockConfig.CAIRO_ZONE).toLocalDate();
    LocalDate birthDate =
        EgyptianNationalIdParser.extractAndVerifyMinimumAge(nationalId, registrationDateCairo);

    if (customerRepository.existsByMobileNumber(mobileNumber)) {
      throw new DuplicateCustomerException("Mobile number is already registered: " + mobileNumber);
    }
    if (customerRepository.existsByNationalId(nationalId)) {
      throw new DuplicateCustomerException("National ID is already registered");
    }

    UUID userId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    UUID walletId = UUID.randomUUID();
    String trimmedName = fullName.trim();
    String encodedPassword = passwordHasher.hash(rawPassword);

    User user = new User(userId, trimmedName, encodedPassword, now);
    userRepository.saveAndFlush(user);

    Customer customer =
        new Customer(
            userId,
            mobileNumber,
            nationalId,
            birthDate,
            VerificationTier.BASIC,
            BASIC_DAILY_BILL_LIMIT,
            null);
    customerRepository.saveAndFlush(customer);

    FinancialAccount financialAccount =
        new FinancialAccount(accountId, AccountType.WALLET, FinancialAccount.DEFAULT_CURRENCY, now);
    financialAccountRepository.saveAndFlush(financialAccount);

    Wallet wallet = new Wallet(accountId, walletId, userId);
    walletRepository.saveAndFlush(wallet);

    auditLogger.record(
        userId.toString(),
        "CustomerRegistrationService",
        "CUSTOMER",
        userId.toString(),
        "CUSTOMER_REGISTERED",
        "Registered BASIC customer with 5000.00 EGP daily limit and initialized EGP wallet "
            + walletId);

    return new CustomerRegistrationResult(
        userId,
        accountId,
        walletId,
        trimmedName,
        mobileNumber,
        nationalId,
        birthDate,
        VerificationTier.BASIC,
        BASIC_DAILY_BILL_LIMIT,
        now);
  }
}
