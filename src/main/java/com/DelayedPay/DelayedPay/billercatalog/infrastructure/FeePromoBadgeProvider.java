package com.DelayedPay.DelayedPay.billercatalog.infrastructure;

import com.DelayedPay.DelayedPay.billercatalog.domain.PromoBadgeProvider;
import com.DelayedPay.DelayedPay.fees.domain.FeeService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

@Component
public class FeePromoBadgeProvider implements PromoBadgeProvider {

  private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

  private final FeeService feeService;
  private final Clock clock;

  public FeePromoBadgeProvider(FeeService feeService, Clock clock) {
    this.feeService = feeService;
    this.clock = clock;
  }

  @Override
  public boolean isPromoActive(String billerCode) {
    return feeService.isPromoActive(billerCode, LocalDate.now(clock.withZone(CAIRO)));
  }
}
