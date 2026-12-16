package com.DelayedPay.DelayedPay.accounts.repository;

import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import com.DelayedPay.DelayedPay.accounts.domain.PaymentHold;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentHoldRepository extends JpaRepository<PaymentHold, UUID> {

  List<PaymentHold> findByAccountIdAndStatus(UUID accountId, HoldStatus status);

  Optional<PaymentHold> findByBillPaymentTransactionId(UUID billPaymentTransactionId);
}
