package com.DelayedPay.DelayedPay.auth;

public enum Role {
  CUSTOMER,
  AGENT,
  ADMIN,
  SUPPORT;

  public String authority() {
    return "ROLE_" + name();
  }
}
