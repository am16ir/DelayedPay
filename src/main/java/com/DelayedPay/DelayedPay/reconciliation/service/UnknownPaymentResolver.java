package com.DelayedPay.DelayedPay.reconciliation.service;

public interface UnknownPaymentResolver {

    void confirmFromSettlement(String paymentReference, String billerReference);

    void failFromSettlement(String paymentReference, String reason);
}
