package com.DelayedPay.DelayedPay.billercatalog.domain;

public class BillerNotFoundException extends RuntimeException {
    public BillerNotFoundException(String code) {
        super("Unknown biller: " + code);
    }
}