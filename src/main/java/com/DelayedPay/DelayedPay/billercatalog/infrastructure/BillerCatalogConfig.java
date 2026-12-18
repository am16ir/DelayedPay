package com.DelayedPay.DelayedPay.billercatalog.infrastructure;

import com.DelayedPay.DelayedPay.billercatalog.domain.BillerCatalog;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BillerCatalogConfig {

    @Bean
    public BillerCatalog billerCatalog(BillerRepository repository) {
        return new BillerCatalog(repository);
    }
}