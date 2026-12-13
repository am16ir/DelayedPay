package com.DelayedPay.DelayedPay.billercatalog.domain;

public class BillerDisabledException extends RuntimeException {
    public BillerDisabledException(String code) {
        super("Biller is disabled: " + code);
    }
}
