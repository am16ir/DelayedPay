package com.DelayedPay.DelayedPay.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionStatus;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionType;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalance;
import com.DelayedPay.DelayedPay.accounts.repository.PaymentHoldRepository;
import com.DelayedPay.DelayedPay.accounts.repository.TransactionRepository;
import com.DelayedPay.DelayedPay.shared.InsufficientBalanceException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class WalletConcurrencyStressTest {

  private static final int CONCURRENT_THREADS = 20;

  @Autowired private CustomerRegistrationService registrationService;

  @Autowired private TopUpService topUpService;

  @Autowired private WalletOperations walletOperations;

  @Autowired private TransactionRepository transactionRepository;

  @Autowired private PaymentHoldRepository paymentHoldRepository;

  @Autowired private TransactionTemplate transactionTemplate;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private Clock clock;

  @Test
  @DisplayName(
      "20 concurrent 100.00 EGP hold attempts on a 150.00 EGP wallet: strictly 1 succeeds and 19 fail")
  void shouldPreventDoubleSpendUnder20ConcurrentHoldAttempts() throws Exception {
    CustomerRegistrationResult customer =
        registrationService.registerCustomer(
            "Concurrency Stress User",
            "010" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000)),
            "2990101010" + String.format("%04d", ThreadLocalRandom.current().nextInt(10_000)),
            "StressPass#2026");

    topUpService.topUpBySimulatedCard(
        customer.userId(),
        "stress-seed-topup",
        new BigDecimal("150.00"),
        "4242424242424242",
        "12/29",
        "123");

    UUID billerId = createBiller();
    List<UUID> billPaymentTxIds = new ArrayList<>(CONCURRENT_THREADS);
    for (int i = 0; i < CONCURRENT_THREADS; i++) {
      billPaymentTxIds.add(createBillPaymentTransaction(customer.accountId(), billerId));
    }

    CountDownLatch readyLatch = new CountDownLatch(CONCURRENT_THREADS);
    CountDownLatch startLatch = new CountDownLatch(1);
    AtomicInteger successCount = new AtomicInteger(0);
    AtomicInteger insufficientCount = new AtomicInteger(0);
    List<Throwable> unexpectedErrors = Collections.synchronizedList(new ArrayList<>());

    ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_THREADS);
    try {
      List<Future<?>> futures = new ArrayList<>(CONCURRENT_THREADS);
      for (int i = 0; i < CONCURRENT_THREADS; i++) {
        final int workerIndex = i;
        final UUID billPaymentTxId = billPaymentTxIds.get(i);
        futures.add(
            executor.submit(() -> {
              readyLatch.countDown();
              try {
                assertThat(startLatch.await(10, TimeUnit.SECONDS)).isTrue();
                walletOperations.holdFunds(
                    customer.accountId(),
                    billPaymentTxId,
                    new BigDecimal("100.00"),
                    "worker-" + workerIndex,
                    "WalletConcurrencyStressTest");
                successCount.incrementAndGet();
              } catch (InsufficientBalanceException expected) {
                insufficientCount.incrementAndGet();
              } catch (Throwable unexpected) {
                unexpectedErrors.add(unexpected);
              }
            }));
      }

      assertThat(readyLatch.await(10, TimeUnit.SECONDS)).isTrue();
      startLatch.countDown();

      for (Future<?> future : futures) {
        future.get(30, TimeUnit.SECONDS);
      }
    } finally {
      executor.shutdownNow();
    }

    assertThat(unexpectedErrors).isEmpty();
    assertThat(successCount.get()).isEqualTo(1);
    assertThat(insufficientCount.get()).isEqualTo(19);

    WalletBalance finalBalance = walletOperations.getBalance(customer.accountId());
    assertThat(finalBalance.availableBalance()).isEqualTo(new BigDecimal("50.00"));
    assertThat(finalBalance.heldBalance()).isEqualTo(new BigDecimal("100.00"));
    assertThat(
            paymentHoldRepository.findByAccountIdAndStatus(customer.accountId(), HoldStatus.ACTIVE))
        .hasSize(1);
  }

  private UUID createBiller() {
    UUID billerId = UUID.randomUUID();
    transactionTemplate.executeWithoutResult(status ->
        jdbcTemplate.update(
            "INSERT INTO billers (biller_id, code, name, category, api_version, is_active) VALUES (?, ?, ?, ?, ?, ?)",
            billerId,
            "STRESS-" + billerId.toString().substring(0, 8),
            "Stress Water Utility",
            "WATER",
            "v1",
            true));
    return billerId;
  }

  private UUID createBillPaymentTransaction(UUID accountId, UUID billerId) {
    UUID txId = UUID.randomUUID();
    Instant now = Instant.now(clock);
    transactionTemplate.executeWithoutResult(status -> {
      transactionRepository.saveAndFlush(
          new Transaction(
              txId,
              accountId,
              TransactionType.BILL_PAYMENT,
              "stress-idem-" + txId,
              new BigDecimal("100.00"),
              new BigDecimal("0.00"),
              new BigDecimal("100.00"),
              TransactionStatus.INITIATED,
              now));
      jdbcTemplate.update(
          "INSERT INTO bill_payments (transaction_id, biller_id, payment_reference, bill_ref, subscriber_account, state, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
          txId,
          billerId,
          "PAY-" + txId.toString().substring(0, 8),
          "BILL-" + txId.toString().substring(0, 8),
          "SUB-STRESS",
          "INITIATED",
          java.sql.Timestamp.from(now));
    });
    return txId;
  }
}
