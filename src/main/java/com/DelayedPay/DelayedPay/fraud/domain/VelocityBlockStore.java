package com.DelayedPay.DelayedPay.fraud.domain;

import java.time.Instant;
import java.util.Optional;

public interface VelocityBlockStore {
  Optional<Instant> blockedUntil(String userId);

  void blockUntil(String userId, Instant until);
}
