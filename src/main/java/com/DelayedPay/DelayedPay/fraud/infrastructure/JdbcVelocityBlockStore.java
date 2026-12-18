package com.DelayedPay.DelayedPay.fraud.infrastructure;

import com.DelayedPay.DelayedPay.fraud.domain.VelocityBlockStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JdbcVelocityBlockStore implements VelocityBlockStore {

  private final JdbcTemplate jdbcTemplate;

  public JdbcVelocityBlockStore(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public Optional<Instant> blockedUntil(String userId) {
    List<Timestamp> rows =
        jdbcTemplate.query(
            "SELECT velocity_blocked_until FROM users WHERE user_id = ?",
            (rs, rowNum) -> rs.getTimestamp("velocity_blocked_until"),
            UUID.fromString(userId));
    if (rows.isEmpty() || rows.get(0) == null) {
      return Optional.empty();
    }
    return Optional.of(rows.get(0).toInstant());
  }

  // REQUIRES_NEW: the block must survive even if the rejected payment's transaction rolls back.
  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void blockUntil(String userId, Instant until) {
    UUID id = UUID.fromString(userId);
    jdbcTemplate.update(
        "UPDATE users SET velocity_blocked_until = ? WHERE user_id = ?", Timestamp.from(until), id);
    jdbcTemplate.update(
        "INSERT INTO audit_logs (audit_id, actor_id, actor_component, target_entity_type,"
            + " target_entity_id, reason_code, details)"
            + " VALUES (?, 'SYSTEM', 'FRAUD_VELOCITY', 'USER', ?, 'VELOCITY_BLOCK', ?)",
        UUID.randomUUID(),
        userId,
        "blocked until " + until);
  }
}
