package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.FinancialAccount;
import com.DelayedPay.DelayedPay.accounts.repository.FinancialAccountRepository;
import com.DelayedPay.DelayedPay.shared.AccountNotFoundException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountLockGuard {

  private final FinancialAccountRepository financialAccountRepository;

  public AccountLockGuard(FinancialAccountRepository financialAccountRepository) {
    this.financialAccountRepository = financialAccountRepository;
  }

  @Transactional
  public FinancialAccount lockAccount(UUID accountId) {
    Objects.requireNonNull(accountId, "accountId must not be null");
    return financialAccountRepository
        .findByIdForUpdate(accountId)
        .orElseThrow(() -> new AccountNotFoundException(accountId));
  }

  @Transactional
  public <T> T executeWithLock(UUID accountId, Function<FinancialAccount, T> action) {
    Objects.requireNonNull(action, "action must not be null");
    FinancialAccount lockedAccount = lockAccount(accountId);
    return action.apply(lockedAccount);
  }

  @Transactional
  public void executeWithLock(UUID accountId, Consumer<FinancialAccount> action) {
    Objects.requireNonNull(action, "action must not be null");
    FinancialAccount lockedAccount = lockAccount(accountId);
    action.accept(lockedAccount);
  }
}
