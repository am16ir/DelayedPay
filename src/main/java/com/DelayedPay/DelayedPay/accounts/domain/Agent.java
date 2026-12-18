package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "agents")
public class Agent {

  @Id
  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "agent_code", length = 50, nullable = false, unique = true)
  private String agentCode;

  @Column(name = "business_name", length = 255, nullable = false)
  private String businessName;

  @Column(name = "is_active", nullable = false)
  private boolean active;

  protected Agent() {}

  public Agent(UUID userId, String agentCode, String businessName, boolean active) {
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.agentCode = Objects.requireNonNull(agentCode, "agentCode must not be null");
    this.businessName = Objects.requireNonNull(businessName, "businessName must not be null");
    this.active = active;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getAgentCode() {
    return agentCode;
  }

  public String getBusinessName() {
    return businessName;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }
}
