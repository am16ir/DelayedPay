package com.DelayedPay.DelayedPay.payment.service;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView;
import com.DelayedPay.DelayedPay.payment.repository.PaymentHistoryRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PaymentHistoryService {

  public static final String ACTOR_COMPONENT = "PaymentHistoryService";
  public static final String TARGET_ENTITY_TYPE = "BILL_PAYMENT";
  public static final String SEARCH_FOUND = "PAYMENT_SEARCH_FOUND";
  public static final String SEARCH_NOT_FOUND = "PAYMENT_SEARCH_NOT_FOUND";
  public static final String SEARCH_FORBIDDEN = "PAYMENT_SEARCH_FORBIDDEN";

  private final PaymentHistoryRepository paymentHistoryRepository;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public PaymentHistoryService(
      PaymentHistoryRepository paymentHistoryRepository, AuditLogger auditLogger, Clock clock) {
    this.paymentHistoryRepository = paymentHistoryRepository;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  public PaymentHistoryView search(String paymentReference, UUID supportUserId) {
    throw new UnsupportedOperationException("US-20 payment history search is not implemented");
  }
}
