package com.DelayedPay.DelayedPay.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.DelayedPay.DelayedPay.accounts.domain.AccountType;
import com.DelayedPay.DelayedPay.accounts.domain.FinancialAccount;
import com.DelayedPay.DelayedPay.accounts.repository.FinancialAccountRepository;
import com.DelayedPay.DelayedPay.shared.AccountNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class AccountLockGuardTest {

  @Autowired private AccountLockGuard accountLockGuard;

  @Autowired private FinancialAccountRepository financialAccountRepository;

  @Autowired private TransactionTemplate transactionTemplate;

  @Autowired private Clock clock;

  private final List<UUID> createdAccountIds = new ArrayList<>();

  @AfterEach
  void tearDown() {
    if (!createdAccountIds.isEmpty()) {
      transactionTemplate.executeWithoutResult(
          status -> financialAccountRepository.deleteAllById(createdAccountIds));
      createdAccountIds.clear();
    }
  }

  @Test
  @DisplayName("lockAccount should throw AccountNotFoundException when account does not exist")
  void shouldThrowAccountNotFoundExceptionWhenAccountDoesNotExist() {
    UUID unknownAccountId = UUID.randomUUID();

    assertThatThrownBy(() -> accountLockGuard.lockAccount(unknownAccountId))
        .isInstanceOf(AccountNotFoundException.class)
        .hasMessageContaining(unknownAccountId.toString());
  }

  @Test
  @DisplayName("lockAccount should acquire pessimistic lock and return existing FinancialAccount")
  void shouldLockExistingFinancialAccount() {
    UUID accountId = persistAccount(AccountType.WALLET);

    FinancialAccount locked = accountLockGuard.lockAccount(accountId);

    assertThat(locked.getAccountId()).isEqualTo(accountId);
    assertThat(locked.getAccountType()).isEqualTo(AccountType.WALLET);
    assertThat(locked.getCurrency()).isEqualTo("EGP");
    assertThat(locked.getCreatedAt()).isNotNull();
  }

  @Test
  @DisplayName("Concurrent operations on the same account must execute strictly sequentially")
  void shouldSerializeConcurrentOperationsOnSameAccountSequentially() throws Exception {
    UUID accountId = persistAccount(AccountType.WALLET);

    CountDownLatch firstLockAcquired = new CountDownLatch(1);
    CountDownLatch startBoth = new CountDownLatch(1);
    AtomicInteger activeWorkers = new AtomicInteger(0);
    AtomicInteger maxObservedConcurrency = new AtomicInteger(0);
    List<String> executionTimeline = java.util.Collections.synchronizedList(new ArrayList<>());

    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      Callable<Integer> firstWorker =
          () -> {
            startBoth.await(5, TimeUnit.SECONDS);
            return accountLockGuard.executeWithLock(
                accountId,
                account -> {
                  int concurrent = activeWorkers.incrementAndGet();
                  maxObservedConcurrency.accumulateAndGet(concurrent, Math::max);
                  executionTimeline.add("T1_ENTER");
                  firstLockAcquired.countDown();
                  sleepQuietly(150);
                  executionTimeline.add("T1_EXIT");
                  activeWorkers.decrementAndGet();
                  return 1;
                });
          };

      Callable<Integer> secondWorker =
          () -> {
            startBoth.await(5, TimeUnit.SECONDS);
            assertThat(firstLockAcquired.await(5, TimeUnit.SECONDS)).isTrue();
            return accountLockGuard.executeWithLock(
                accountId,
                account -> {
                  int concurrent = activeWorkers.incrementAndGet();
                  maxObservedConcurrency.accumulateAndGet(concurrent, Math::max);
                  executionTimeline.add("T2_ENTER");
                  sleepQuietly(50);
                  executionTimeline.add("T2_EXIT");
                  activeWorkers.decrementAndGet();
                  return 2;
                });
          };

      Future<Integer> f1 = executor.submit(firstWorker);
      Future<Integer> f2 = executor.submit(secondWorker);

      startBoth.countDown();

      assertThat(f1.get(10, TimeUnit.SECONDS)).isEqualTo(1);
      assertThat(f2.get(10, TimeUnit.SECONDS)).isEqualTo(2);
      assertThat(maxObservedConcurrency.get()).isEqualTo(1);
      assertThat(executionTimeline).containsExactly("T1_ENTER", "T1_EXIT", "T2_ENTER", "T2_EXIT");
    } finally {
      executor.shutdownNow();
    }
  }

  private UUID persistAccount(AccountType accountType) {
    UUID accountId = UUID.randomUUID();
    transactionTemplate.executeWithoutResult(status ->
        financialAccountRepository.saveAndFlush(
            new FinancialAccount(accountId, accountType, Instant.now(clock))));
    createdAccountIds.add(accountId);
    return accountId;
  }

  private static void sleepQuietly(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted during lock contention test", e);
    }
  }
}
