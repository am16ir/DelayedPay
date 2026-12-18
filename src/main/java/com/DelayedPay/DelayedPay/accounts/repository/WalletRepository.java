package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.Wallet;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

  Optional<Wallet> findByCustomerId(UUID customerId);

  Optional<Wallet> findByWalletId(UUID walletId);
}
