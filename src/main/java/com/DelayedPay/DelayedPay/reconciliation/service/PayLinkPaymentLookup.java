package com.DelayedPay.DelayedPay.reconciliation.service;

import com.DelayedPay.DelayedPay.reconciliation.domain.PayLinkPaymentRecord;
import java.time.LocalDate;
import java.util.List;

public interface PayLinkPaymentLookup {

  List<PayLinkPaymentRecord> findPaymentsForDate(String billerCode, LocalDate date);
}
