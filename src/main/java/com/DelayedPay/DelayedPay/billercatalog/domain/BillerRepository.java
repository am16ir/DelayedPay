package com.DelayedPay.DelayedPay.billercatalog.domain;

import java.util.List;
import java.util.Optional;

public interface BillerRepository {
    List<Biller> findAll();

    Optional<Biller> findByCode(String code);
}