package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.KycRequest;
import com.DelayedPay.DelayedPay.accounts.domain.KycStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KycRequestRepository extends JpaRepository<KycRequest, UUID> {

  List<KycRequest> findByCustomerIdOrderBySubmittedAtDesc(UUID customerId);

  boolean existsByCustomerIdAndStatus(UUID customerId, KycStatus status);

  long countByCustomerIdAndStatusAndSubmittedAtGreaterThanEqualAndSubmittedAtLessThan(
      UUID customerId, KycStatus status, Instant startInclusive, Instant endExclusive);
}
