package com.DelayedPay.DelayedPay.auth;

public enum Role {
  CUSTOMER,
  AGENT,
  ADMIN;

  public String authority() {
    return "ROLE_" + name();
  }
}
