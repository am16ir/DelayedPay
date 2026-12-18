package com.DelayedPay.DelayedPay.fraud.domain;

import com.DelayedPay.DelayedPay.fraud.config.VelocityConfig;

public interface VelocityConfigProvider {
  VelocityConfig current();
}
