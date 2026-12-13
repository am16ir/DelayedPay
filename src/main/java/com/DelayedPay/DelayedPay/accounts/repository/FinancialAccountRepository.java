package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.FinancialAccount;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FinancialAccountRepository extends JpaRepository<FinancialAccount, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT fa FROM FinancialAccount fa WHERE fa.accountId = :accountId")
  Optional<FinancialAccount> findByIdForUpdate(@Param("accountId") UUID accountId);
}
