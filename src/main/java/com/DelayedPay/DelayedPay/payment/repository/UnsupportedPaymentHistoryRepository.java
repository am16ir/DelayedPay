package com.DelayedPay.DelayedPay.payment.repository;

import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * Temporary red-phase stub so the application context can start before the persistence adapter for
 * US-20 is implemented in the next TDD step.
 */
@Repository
public class UnsupportedPaymentHistoryRepository implements PaymentHistoryRepository {

  @Override
  public Optional<PaymentHistorySnapshot> findByPaymentReferenceIgnoreCase(
      String paymentReference) {
    throw new UnsupportedOperationException("US-20 payment history repository is not implemented");
  }
}
