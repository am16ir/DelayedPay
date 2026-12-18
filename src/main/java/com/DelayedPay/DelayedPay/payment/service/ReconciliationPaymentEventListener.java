package com.DelayedPay.DelayedPay.payment.service;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentConfirmedEvent;
import com.DelayedPay.DelayedPay.reconciliation.event.SettlementPaymentFailedEvent;
import com.DelayedPay.DelayedPay.reconciliation.service.UnknownPaymentResolver;

@Component
public class ReconciliationPaymentEventListener {

  private final UnknownPaymentResolver unknownPaymentResolver;

  public ReconciliationPaymentEventListener(UnknownPaymentResolver unknownPaymentResolver) {
    this.unknownPaymentResolver = unknownPaymentResolver;
  }

  @EventListener
  public void onConfirmed(SettlementPaymentConfirmedEvent event) {
    unknownPaymentResolver.confirmFromSettlement(event.paymentReference(), event.billerReference());
  }

  @EventListener
  public void onFailed(SettlementPaymentFailedEvent event) {
    unknownPaymentResolver.failFromSettlement(event.paymentReference(), event.reason());
  }
}
