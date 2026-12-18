package com.DelayedPay.DelayedPay.billercatalog.domain;

public class BillerAlreadyExistsException extends RuntimeException {
    public BillerAlreadyExistsException(String code) {
        super("Biller already exists: " + code);
    }
}