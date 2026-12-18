package com.DelayedPay.DelayedPay.payment.listener;

import com.DelayedPay.DelayedPay.payment.retry.service.UnknownPaymentRetryService;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentConfirmedEvent;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentFailedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class SettlementPaymentEventListener {

  private static final Logger log = LoggerFactory.getLogger(SettlementPaymentEventListener.class);

  private final UnknownPaymentRetryService retryService;

  public SettlementPaymentEventListener(UnknownPaymentRetryService retryService) {
    this.retryService = retryService;
  }

  @EventListener
  public void onSettlementPaymentConfirmed(SettlementPaymentConfirmedEvent event) {
    if (event == null || isBlank(event.paymentReference())) {
      log.warn("Ignoring settlement confirmation event with missing payment reference");
      return;
    }
    retryService.confirmFromSettlement(event.paymentReference(), event.billerReference());
  }

  @EventListener
  public void onSettlementPaymentFailed(SettlementPaymentFailedEvent event) {
    if (event == null || isBlank(event.paymentReference())) {
      log.warn("Ignoring settlement failure event with missing payment reference");
      return;
    }
    retryService.failFromSettlement(event.paymentReference(), event.reason());
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
