package com.DelayedPay.DelayedPay.shared;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

  public static final ZoneId CAIRO_ZONE = ZoneId.of("Africa/Cairo");

  @Bean
  public Clock clock() {
    return Clock.system(CAIRO_ZONE);
  }
}
