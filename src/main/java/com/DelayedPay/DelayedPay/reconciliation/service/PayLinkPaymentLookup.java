package com.DelayedPay.DelayedPay.reconciliation.service;

import java.time.LocalDate;
import java.util.List;

import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;

public interface PayLinkPaymentLookup {

    List<PayLinkPaymentRecord> findPaymentsForDate(String billerCode, LocalDate date);
}
