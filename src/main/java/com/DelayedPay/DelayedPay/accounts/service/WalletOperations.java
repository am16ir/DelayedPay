package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntry;
import com.DelayedPay.DelayedPay.accounts.domain.PaymentHold;
import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionType;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalance;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface WalletOperations {

  WalletBalance getBalance(UUID accountId);

  PaymentHold holdFunds(
      UUID accountId,
      UUID billPaymentTransactionId,
      BigDecimal amount,
      String actorId,
      String actorComponent);

  PaymentHold captureHold(
      UUID billPaymentTransactionId,
      BigDecimal principalAmount,
      BigDecimal feeAmount,
      String actorId,
      String actorComponent);

  PaymentHold releaseHold(
      UUID billPaymentTransactionId,
      String reasonCode,
      String details,
      String actorId,
      String actorComponent);

  Optional<LedgerEntry> creditCommission(
      UUID terminalAccountId,
      UUID billPaymentTransactionId,
      BigDecimal commissionAmount,
      String actorId,
      String actorComponent);

  LedgerEntry reverseEntry(UUID originalEntryId, UUID adminUserId, String reason);

  Page<Transaction> getTransactionHistory(
      UUID accountId,
      TransactionType type,
      Instant fromInclusive,
      Instant toExclusive,
      Pageable pageable);
}
