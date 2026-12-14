package com.DelayedPay.DelayedPay.accounts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "admins")
public class Admin {

  @Id
  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "employee_code", length = 50, nullable = false, unique = true)
  private String employeeCode;

  @Column(name = "role_scope", length = 100, nullable = false)
  private String roleScope;

  @Column(name = "is_active", nullable = false)
  private boolean active;

  protected Admin() {}

  public Admin(UUID userId, String employeeCode, String roleScope, boolean active) {
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.employeeCode = Objects.requireNonNull(employeeCode, "employeeCode must not be null");
    this.roleScope = Objects.requireNonNull(roleScope, "roleScope must not be null");
    this.active = active;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getEmployeeCode() {
    return employeeCode;
  }

  public String getRoleScope() {
    return roleScope;
  }

  public void setRoleScope(String roleScope) {
    this.roleScope = Objects.requireNonNull(roleScope, "roleScope must not be null");
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }
}
