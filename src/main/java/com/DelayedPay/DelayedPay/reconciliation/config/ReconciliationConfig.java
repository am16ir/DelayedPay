package com.DelayedPay.DelayedPay.reconciliation.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReconciliationConfig {

  @Bean
  @ConditionalOnMissingBean(Clock.class)
  Clock reconciliationClock() {
    return Clock.system(ZoneId.of("Africa/Cairo"));
  }
}
