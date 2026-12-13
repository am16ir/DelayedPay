package com.DelayedPay.DelayedPay.billercatalog.domain;

import java.util.List;

public class BillerCatalog {
    private final BillerRepository repository;

    public BillerCatalog(BillerRepository repository) {
        this.repository = repository;
    }

    public List<Biller> getActiveBillers() {
        return repository.findAll().stream().filter(Biller::active).toList();
    }

    public Biller getBiller(String code) {
        Biller biller =
                repository.findByCode(code).orElseThrow(() -> new BillerNotFoundException(code));
        if (!biller.active()) {
            throw new BillerDisabledException(code);
        }
        return biller;
    }
}