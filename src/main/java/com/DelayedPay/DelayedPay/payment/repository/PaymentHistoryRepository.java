package com.DelayedPay.DelayedPay.payment.repository;

import com.DelayedPay.DelayedPay.payment.domain.PaymentHistorySnapshot;
import java.util.Optional;

public interface PaymentHistoryRepository {

  Optional<PaymentHistorySnapshot> findByPaymentReferenceIgnoreCase(String paymentReference);
}
