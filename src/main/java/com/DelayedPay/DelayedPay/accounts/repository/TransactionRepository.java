package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

  Optional<Transaction> findByAccountIdAndIdempotencyKey(UUID accountId, String idempotencyKey);

  List<Transaction> findByAccountIdOrderByCreatedAtDesc(UUID accountId);
}
