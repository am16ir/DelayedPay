package com.DelayedPay.DelayedPay.fraud.config;

import com.DelayedPay.DelayedPay.fraud.domain.AccountStatusCheck;
import com.DelayedPay.DelayedPay.fraud.domain.AccountStatusLookup;
import com.DelayedPay.DelayedPay.fraud.domain.DailyLimitCheck;
import com.DelayedPay.DelayedPay.fraud.domain.DailyUsageLookup;
import com.DelayedPay.DelayedPay.fraud.domain.FraudCheckChain;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfigProvider;
import com.DelayedPay.DelayedPay.fraud.domain.SingleLimitCheck;
import com.DelayedPay.DelayedPay.fraud.domain.VelocityBlockStore;
import com.DelayedPay.DelayedPay.fraud.domain.VelocityCheck;
import com.DelayedPay.DelayedPay.fraud.domain.VelocityConfigProvider;
import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FraudConfig {

  @Bean
  public FraudCheckChain fraudCheckChain(
      AccountStatusLookup accounts,
      VelocityConfigProvider velocityConfig,
      VelocityBlockStore blocks,
      LimitConfigProvider limits,
      DailyUsageLookup usage) {
    return new FraudCheckChain(
        List.of(
            new AccountStatusCheck(accounts),
            new VelocityCheck(velocityConfig, blocks, Clock.systemUTC()),
            new SingleLimitCheck(limits),
            new DailyLimitCheck(usage)));
  }
}
