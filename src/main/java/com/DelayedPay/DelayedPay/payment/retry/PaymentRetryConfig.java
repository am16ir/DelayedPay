package com.DelayedPay.DelayedPay.payment.retry;

import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfigProvider;
import com.DelayedPay.DelayedPay.fees.domain.FeeService;
import com.DelayedPay.DelayedPay.payment.retry.adapter.JdbcPaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.adapter.TaskSchedulerRetryScheduler;
import com.DelayedPay.DelayedPay.payment.retry.adapter.WalletPaymentSettlementAdapter;
import com.DelayedPay.DelayedPay.payment.retry.command.CheckBillerStatusCommand;
import com.DelayedPay.DelayedPay.payment.retry.command.UnknownPaymentRetryCommand;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentRetryStore;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort;
import com.DelayedPay.DelayedPay.payment.retry.port.PaymentSettlementPort.CommissionPort;
import com.DelayedPay.DelayedPay.payment.retry.port.RetrySchedulerPort;
import com.DelayedPay.DelayedPay.payment.retry.service.BillerCallTimeoutGuard;
import com.DelayedPay.DelayedPay.payment.retry.service.PaymentTimeoutHandler;
import com.DelayedPay.DelayedPay.payment.retry.service.UnknownPaymentRetryService;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
public class PaymentRetryConfig {

    @Bean(name = "paymentRetryTaskScheduler")
    public TaskScheduler paymentRetryTaskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("payment-retry-");
        scheduler.initialize();
        return scheduler;
    }

    @Bean
    public BillerCallTimeoutGuard billerCallTimeoutGuard(
            @Value("${paylink.billers.timeout-ms:${BILLER_TIMEOUT_MS:10000}}") long timeoutMs,
            @Value("${paylink.billers.max-concurrency-per-biller:4}") int maxConcurrencyPerBiller) {
        return new BillerCallTimeoutGuard(Duration.ofMillis(timeoutMs), maxConcurrencyPerBiller);
    }

    @Bean
    @ConditionalOnMissingBean(CommissionPort.class)
    public CommissionPort commissionPort(ObjectProvider<FeeConfigProvider> feeConfigProvider) {
        return feeAmount -> {
            FeeConfigProvider provider = feeConfigProvider.getIfAvailable();
            if (provider == null) {
                throw new IllegalStateException(
                        "FeeConfigProvider bean is required to calculate POS_TERMINAL agent commission");
            }
            return new FeeService(provider, null).calculateCommission(feeAmount);
        };
    }

    @Bean
    public PaymentRetryStore paymentRetryStore(JdbcTemplate jdbcTemplate) {
        return new JdbcPaymentRetryStore(jdbcTemplate);
    }

    @Bean
    public PaymentSettlementPort paymentSettlementPort(
            WalletOperations walletOperations, CommissionPort commissionPort) {
        return new WalletPaymentSettlementAdapter(walletOperations, commissionPort);
    }

    @Bean
    public RetrySchedulerPort retrySchedulerPort(
            @Qualifier("paymentRetryTaskScheduler") TaskScheduler taskScheduler) {
        return new TaskSchedulerRetryScheduler(taskScheduler);
    }

    @Bean
    public UnknownPaymentRetryCommand unknownPaymentRetryCommand(
            BillerAdapterFactory billerAdapterFactory, BillerCallTimeoutGuard timeoutGuard) {
        return new CheckBillerStatusCommand(billerAdapterFactory, timeoutGuard);
    }

    @Bean
    public UnknownPaymentRetryService unknownPaymentRetryService(
            PaymentRetryStore store,
            UnknownPaymentRetryCommand command,
            PaymentSettlementPort settlementPort,
            RetrySchedulerPort scheduler,
            PlatformTransactionManager transactionManager,
            ApplicationEventPublisher eventPublisher) {
        return new UnknownPaymentRetryService(
                store,
                command,
                settlementPort,
                scheduler,
                new TransactionTemplate(transactionManager),
                eventPublisher,
                Clock.systemUTC());
    }

    @Bean
    public PaymentTimeoutHandler paymentTimeoutHandler(
            PaymentRetryStore store,
            UnknownPaymentRetryService retryService,
            PlatformTransactionManager transactionManager) {
        return new PaymentTimeoutHandler(
                store, retryService, new TransactionTemplate(transactionManager), Clock.systemUTC());
    }
}