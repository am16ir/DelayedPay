package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

  List<LedgerEntry> findByAccountIdOrderByCreatedAtAsc(UUID accountId);

  List<LedgerEntry> findByTransactionId(UUID transactionId);

  boolean existsByReversalOfEntryId(UUID reversalOfEntryId);
}
