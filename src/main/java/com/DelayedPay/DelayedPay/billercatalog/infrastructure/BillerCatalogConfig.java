package com.DelayedPay.DelayedPay.billercatalog.infrastructure;

import com.DelayedPay.DelayedPay.billercatalog.domain.BillerCatalog;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerRepository;
import com.DelayedPay.DelayedPay.billercatalog.domain.PromoBadgeProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BillerCatalogConfig {

  @Bean
  public BillerCatalog billerCatalog(
      BillerRepository repository, PromoBadgeProvider promoBadgeProvider) {
    return new BillerCatalog(repository, promoBadgeProvider);
  }
}
