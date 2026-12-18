package com.DelayedPay.DelayedPay.fraud.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.DelayedPay.DelayedPay.fraud.config.VelocityConfig;
import com.DelayedPay.DelayedPay.shared.dto.PaymentCheckContext;
import com.DelayedPay.DelayedPay.shared.errors.RejectReason;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VelocityCheckTest {

  private static final VelocityConfig CONFIG = new VelocityConfig(5, 60, 10);
  private static final Instant START = Instant.parse("2026-12-18T10:00:00Z");

  private MutableClock clock;
  private FakeBlockStore blocks;
  private VelocityCheck check;

  @BeforeEach
  void setUp() {
    clock = new MutableClock(START);
    blocks = new FakeBlockStore();
    check = new VelocityCheck(() -> CONFIG, blocks, clock);
  }

  @Test
  void fiveAttemptsInTheWindowAreAccepted() {
    for (int i = 0; i < 5; i++) {
      assertNull(check.check(ctx("u1")));
    }
  }

  @Test
  void sixthAttemptIsRejectedAndBlocksForTenMinutes() {
    for (int i = 0; i < 5; i++) {
      check.check(ctx("u1"));
    }

    assertEquals(RejectReason.VELOCITY_LIMIT_EXCEEDED, check.check(ctx("u1")));
    assertEquals(Optional.of(START.plus(Duration.ofMinutes(10))), blocks.blockedUntil("u1"));
  }

  @Test
  void blockedAccountIsRejectedWithoutExtendingTheBlock() {
    for (int i = 0; i < 6; i++) {
      check.check(ctx("u1"));
    }
    Instant originalExpiry = blocks.blockedUntil("u1").orElseThrow();

    clock.advance(Duration.ofMinutes(1));

    assertEquals(RejectReason.ACCOUNT_TEMPORARILY_BLOCKED, check.check(ctx("u1")));
    assertEquals(Optional.of(originalExpiry), blocks.blockedUntil("u1"));
  }

  @Test
  void slowAttemptsNeverTriggerTheBlock() {
    for (int i = 0; i < 10; i++) {
      assertNull(check.check(ctx("u1")));
      clock.advance(Duration.ofSeconds(20));
    }
  }

  @Test
  void afterTheBlockExpiresTheCounterRestarts() {
    for (int i = 0; i < 6; i++) {
      check.check(ctx("u1"));
    }
    clock.advance(Duration.ofMinutes(10).plusSeconds(1));

    for (int i = 0; i < 5; i++) {
      assertNull(check.check(ctx("u1")));
    }
    assertEquals(RejectReason.VELOCITY_LIMIT_EXCEEDED, check.check(ctx("u1")));
  }

  @Test
  void usersAreCountedIndependently() {
    for (int i = 0; i < 6; i++) {
      check.check(ctx("u1"));
    }

    assertNull(check.check(ctx("u2")));
  }

  private static PaymentCheckContext ctx(String userId) {
    return new PaymentCheckContext(userId, "acct-" + userId, new BigDecimal("100.00"), "key");
  }

  private static class FakeBlockStore implements VelocityBlockStore {
    private final Map<String, Instant> blocked = new HashMap<>();

    @Override
    public Optional<Instant> blockedUntil(String userId) {
      return Optional.ofNullable(blocked.get(userId));
    }

    @Override
    public void blockUntil(String userId, Instant until) {
      blocked.put(userId, until);
    }
  }

  private static class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant start) {
      this.now = start;
    }

    void advance(Duration d) {
      now = now.plus(d);
    }

    @Override
    public ZoneId getZone() {
      return ZoneId.of("UTC");
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
