package com.DelayedPay.DelayedPay.fraud.domain;

import com.DelayedPay.DelayedPay.fraud.config.VelocityConfig;
import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import com.DelayedPay.DelayedPay.shared.interfaces.PaymentCheck;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class VelocityCheck implements PaymentCheck {

  private final VelocityConfigProvider configProvider;
  private final VelocityBlockStore blocks;
  private final Clock clock;
  private final Map<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();

  public VelocityCheck(
      VelocityConfigProvider configProvider, VelocityBlockStore blocks, Clock clock) {
    this.configProvider = configProvider;
    this.blocks = blocks;
    this.clock = clock;
  }

  @Override
  public RejectReason check(PaymentCheckContext context) {
    String userId = context.userId();
    Deque<Instant> window = attempts.computeIfAbsent(userId, k -> new ArrayDeque<>());

    synchronized (window) { // one user's attempts are counted one at a time
      Instant now = clock.instant();

      Optional<Instant> blockedUntil = blocks.blockedUntil(userId);
      if (blockedUntil.isPresent() && now.isBefore(blockedUntil.get())) {
        return RejectReason.ACCOUNT_TEMPORARILY_BLOCKED; // not counted, block not extended
      }

      VelocityConfig config = configProvider.current();
      Instant windowStart = now.minusSeconds(config.windowSeconds());
      while (!window.isEmpty() && !window.peekFirst().isAfter(windowStart)) {
        window.pollFirst();
      }

      window.addLast(now);

      if (window.size() > config.maxAttempts()) {
        blocks.blockUntil(userId, now.plus(Duration.ofMinutes(config.blockMinutes())));
        window.clear(); // counter restarts after the block
        return RejectReason.VELOCITY_LIMIT_EXCEEDED;
      }
      return null;
    }
  }
}
