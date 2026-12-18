package com.DelayedPay.DelayedPay.reconciliation.config;

import com.DelayedPay.DelayedPay.reconciliation.service.PayLinkPaymentLookup;
import com.DelayedPay.DelayedPay.reconciliation.service.ReconciliationService;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReconciliationConfig {

  @Bean
  @ConditionalOnMissingBean(Clock.class)
  Clock reconciliationClock() {
    return Clock.system(ZoneId.of("Africa/Cairo"));
  }

  @Bean
  @ConditionalOnBean(PayLinkPaymentLookup.class)
  ReconciliationService reconciliationService(
      PayLinkPaymentLookup paymentLookup, ApplicationEventPublisher eventPublisher, Clock clock) {
    return new ReconciliationService(paymentLookup, eventPublisher, clock);
  }
}
