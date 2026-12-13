package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.AccountBlock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountBlockRepository extends JpaRepository<AccountBlock, UUID> {

  List<AccountBlock> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
