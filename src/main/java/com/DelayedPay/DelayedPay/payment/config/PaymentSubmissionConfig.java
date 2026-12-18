package com.DelayedPay.DelayedPay.payment.config;

import com.DelayedPay.DelayedPay.accounts.repository.TransactionRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.accounts.service.AccountLockGuard;
import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.fees.domain.BillerFeeTypeLookup;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfig;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfigProvider;
import com.DelayedPay.DelayedPay.fees.domain.FeeService;
import com.DelayedPay.DelayedPay.fees.domain.FeeType;
import com.DelayedPay.DelayedPay.fraud.domain.AccountStatusCheck;
import com.DelayedPay.DelayedPay.fraud.domain.AccountStatusLookup;
import com.DelayedPay.DelayedPay.fraud.domain.DailyLimitCheck;
import com.DelayedPay.DelayedPay.fraud.domain.DailyUsageLookup;
import com.DelayedPay.DelayedPay.fraud.domain.FraudCheckChain;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfig;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfigProvider;
import com.DelayedPay.DelayedPay.fraud.domain.SingleLimitCheck;
import com.DelayedPay.DelayedPay.payment.repository.JdbcBillPaymentSubmissionStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.payment.retry.service.BillerCallTimeoutGuard;
import com.DelayedPay.DelayedPay.payment.retry.service.PaymentTimeoutHandler;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionOperations;

@Configuration
public class PaymentSubmissionConfig {

  @Bean
  @ConditionalOnMissingBean
  public FeeConfigProvider feeConfigProvider(JdbcTemplate jdbcTemplate) {
    return () ->
        jdbcTemplate
            .query(
                """
                SELECT fixed_fee, percentage_rate, min_percentage_fee, tier_threshold,
                       low_tier_fee, high_tier_fee, promo_biller_code, promo_start,
                       promo_end, commission_rate
                FROM fee_configs
                ORDER BY updated_at DESC
                LIMIT 1
                """,
                (rs, rowNum) ->
                    new FeeConfig(
                        rs.getBigDecimal("fixed_fee"),
                        rs.getBigDecimal("percentage_rate"),
                        rs.getBigDecimal("min_percentage_fee"),
                        rs.getBigDecimal("tier_threshold"),
                        rs.getBigDecimal("low_tier_fee"),
                        rs.getBigDecimal("high_tier_fee"),
                        rs.getString("promo_biller_code"),
                        rs.getObject("promo_start", LocalDate.class),
                        rs.getObject("promo_end", LocalDate.class),
                        rs.getBigDecimal("commission_rate")))
            .stream()
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No fee_configs row is configured"));
  }

  @Bean
  @ConditionalOnMissingBean
  public BillerFeeTypeLookup billerFeeTypeLookup(JdbcTemplate jdbcTemplate) {
    return billerCode ->
        jdbcTemplate
            .query(
                "SELECT fee_type FROM billers WHERE code = ?",
                (rs, rowNum) -> rs.getString("fee_type"),
                billerCode)
            .stream()
            .findFirst()
            .map(FeeType::valueOf)
            .orElseThrow(() -> new BillerNotFoundException(billerCode));
  }

  @Bean
  @ConditionalOnMissingBean
  public FeeService feeService(
      FeeConfigProvider feeConfigProvider, BillerFeeTypeLookup billerFeeTypeLookup) {
    return new FeeService(feeConfigProvider, billerFeeTypeLookup);
  }

  @Bean
  @ConditionalOnMissingBean
  public AccountStatusLookup accountStatusLookup(UserRepository userRepository, Clock clock) {
    return userId ->
        userRepository
            .findById(UUID.fromString(userId))
            .map(user -> user.isBlocked(clock.instant()))
            .orElse(true);
  }

  @Bean
  @ConditionalOnMissingBean
  public LimitConfigProvider limitConfigProvider(JdbcTemplate jdbcTemplate) {
    return () ->
        jdbcTemplate
            .query(
                """
                SELECT min_single_payment, max_single_payment, basic_daily_limit,
                       verified_daily_limit, terminal_daily_limit
                FROM limit_configs
                ORDER BY updated_at DESC
                LIMIT 1
                """,
                (rs, rowNum) ->
                    new LimitConfig(
                        rs.getBigDecimal("min_single_payment"),
                        rs.getBigDecimal("max_single_payment"),
                        rs.getBigDecimal("basic_daily_limit"),
                        rs.getBigDecimal("verified_daily_limit"),
                        rs.getBigDecimal("terminal_daily_limit")))
            .stream()
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No limit_configs row is configured"));
  }

  @Bean
  @ConditionalOnMissingBean
  public DailyUsageLookup dailyUsageLookup(JdbcTemplate jdbcTemplate, Clock clock) {
    return new DailyUsageLookup() {
      @Override
      public BigDecimal dailyLimit(String accountId) {
        UUID account = UUID.fromString(accountId);
        List<BigDecimal> walletLimits =
            jdbcTemplate.query(
                """
                SELECT c.daily_bill_limit
                FROM wallets w
                JOIN customers c ON c.user_id = w.customer_id
                WHERE w.account_id = ?
                """,
                (rs, rowNum) -> rs.getBigDecimal("daily_bill_limit"),
                account);
        if (!walletLimits.isEmpty()) {
          return walletLimits.get(0);
        }
        return jdbcTemplate
            .query(
                "SELECT daily_bill_limit FROM pos_terminals WHERE account_id = ?",
                (rs, rowNum) -> rs.getBigDecimal("daily_bill_limit"),
                account)
            .stream()
            .findFirst()
            .orElseThrow(
                () -> new IllegalStateException("No daily limit for account " + accountId));
      }

      @Override
      public BigDecimal usedToday(String accountId) {
        Instant startOfDay = LocalDate.now(clock).atStartOfDay(clock.getZone()).toInstant();
        BigDecimal used =
            jdbcTemplate.queryForObject(
                """
                SELECT COALESCE(SUM(t.principal_amount), 0)
                FROM transactions t
                WHERE t.account_id = ?
                  AND t.transaction_type = 'BILL_PAYMENT'
                  AND t.status NOT IN ('REJECTED', 'FAILED', 'REFUNDED')
                  AND t.created_at >= ?
                """,
                BigDecimal.class,
                UUID.fromString(accountId),
                OffsetDateTime.ofInstant(startOfDay, ZoneOffset.UTC));
        return used == null ? BigDecimal.ZERO : used;
      }
    };
  }

  @Bean
  @ConditionalOnMissingBean
  public FraudCheckChain fraudCheckChain(
      AccountStatusLookup accountStatusLookup,
      LimitConfigProvider limitConfigProvider,
      DailyUsageLookup dailyUsageLookup) {
    return new FraudCheckChain(
        List.of(
            new AccountStatusCheck(accountStatusLookup),
            new SingleLimitCheck(limitConfigProvider),
            new DailyLimitCheck(dailyUsageLookup)));
  }

  @Bean
  @ConditionalOnMissingBean
  public JdbcBillPaymentSubmissionStore billPaymentSubmissionStore(JdbcTemplate jdbcTemplate) {
    return new JdbcBillPaymentSubmissionStore(jdbcTemplate);
  }

  @Bean
  @ConditionalOnMissingBean
  public BillPaymentSubmissionService billPaymentSubmissionService(
      TransactionRepository transactionRepository,
      JdbcBillPaymentSubmissionStore billPaymentSubmissionStore,
      WalletOperations walletOperations,
      AccountLockGuard accountLockGuard,
      FeeService feeService,
      FraudCheckChain fraudCheckChain,
      BillerAdapterFactory billerAdapterFactory,
      BillerCallTimeoutGuard billerCallTimeoutGuard,
      PaymentRetryStore paymentRetryStore,
      PaymentSettlementPort paymentSettlementPort,
      PaymentTimeoutHandler paymentTimeoutHandler,
      AuditLogger auditLogger,
      ApplicationEventPublisher eventPublisher,
      TransactionOperations transactionOperations,
      Clock clock) {
    return new BillPaymentSubmissionService(
        transactionRepository,
        billPaymentSubmissionStore,
        walletOperations,
        accountLockGuard,
        feeService,
        fraudCheckChain,
        billerAdapterFactory,
        billerCallTimeoutGuard,
        paymentRetryStore,
        paymentSettlementPort,
        paymentTimeoutHandler,
        auditLogger,
        eventPublisher,
        transactionOperations,
        clock);
  }
}
