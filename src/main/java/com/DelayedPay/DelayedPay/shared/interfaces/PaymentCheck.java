package com.DelayedPay.DelayedPay.shared.interfaces;

import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;

public interface PaymentCheck {
    RejectReason check(PaymentCheckContext context);
}