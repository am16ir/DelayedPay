package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "pos_terminals")
public class PosTerminal {

  @Id
  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Column(name = "terminal_id", nullable = false, unique = true, updatable = false)
  private UUID terminalId;

  @Column(name = "agent_id", nullable = false, updatable = false)
  private UUID agentId;

  @Column(name = "serial_number", length = 100, nullable = false, unique = true, updatable = false)
  private String serialNumber;

  @Column(name = "daily_bill_limit", precision = 12, scale = 2, nullable = false)
  private BigDecimal dailyBillLimit;

  @Column(name = "is_active", nullable = false)
  private boolean active;

  protected PosTerminal() {}

  public PosTerminal(
      UUID accountId,
      UUID terminalId,
      UUID agentId,
      String serialNumber,
      BigDecimal dailyBillLimit,
      boolean active) {
    this.accountId = Objects.requireNonNull(accountId, "accountId must not be null");
    this.terminalId = Objects.requireNonNull(terminalId, "terminalId must not be null");
    this.agentId = Objects.requireNonNull(agentId, "agentId must not be null");
    this.serialNumber = Objects.requireNonNull(serialNumber, "serialNumber must not be null");
    this.dailyBillLimit = Objects.requireNonNull(dailyBillLimit, "dailyBillLimit must not be null");
    this.active = active;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getTerminalId() {
    return terminalId;
  }

  public UUID getAgentId() {
    return agentId;
  }

  public String getSerialNumber() {
    return serialNumber;
  }

  public BigDecimal getDailyBillLimit() {
    return dailyBillLimit;
  }

  public void setDailyBillLimit(BigDecimal dailyBillLimit) {
    this.dailyBillLimit = Objects.requireNonNull(dailyBillLimit, "dailyBillLimit must not be null");
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }
}
