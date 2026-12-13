package com.DelayedPay.DelayedPay.billercatalog.domain;

import java.util.List;

public class BillerCatalog {
    private final BillerRepository repository;

    public BillerCatalog(BillerRepository repository) {
        this.repository = repository;
    }

    public List<Biller> getActiveBillers() {
        throw new UnsupportedOperationException();
    }

    public Biller getBiller(String code) {
        throw new UnsupportedOperationException();
    }
}