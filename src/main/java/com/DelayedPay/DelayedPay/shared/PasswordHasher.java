package com.DelayedPay.DelayedPay.shared;

public interface PasswordHasher {

  String hash(String rawPassword);

  boolean matches(String rawPassword, String encodedPassword);
}
