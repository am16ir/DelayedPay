package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TransactionRepository
    extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

  Optional<Transaction> findByAccountIdAndIdempotencyKey(UUID accountId, String idempotencyKey);

  List<Transaction> findByAccountIdOrderByCreatedAtDesc(UUID accountId);
}
