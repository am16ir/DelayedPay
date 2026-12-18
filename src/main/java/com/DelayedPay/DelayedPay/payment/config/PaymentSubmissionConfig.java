package com.DelayedPay.DelayedPay.payment.config;

import com.DelayedPay.DelayedPay.accounts.repository.TransactionRepository;
import com.DelayedPay.DelayedPay.accounts.service.AccountLockGuard;
import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.fees.domain.FeeService;
import com.DelayedPay.DelayedPay.fraud.domain.FraudCheckChain;
import com.DelayedPay.DelayedPay.payment.repository.JdbcBillPaymentSubmissionStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.payment.retry.service.BillerCallTimeoutGuard;
import com.DelayedPay.DelayedPay.payment.retry.service.PaymentTimeoutHandler;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService;
import java.time.Clock;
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
