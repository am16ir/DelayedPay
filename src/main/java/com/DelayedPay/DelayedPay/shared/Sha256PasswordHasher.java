package com.DelayedPay.DelayedPay.shared;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class Sha256PasswordHasher implements PasswordHasher {

  private static final String PREFIX = "sha256$";
  private static final int SALT_BYTES = 16;

  private final SecureRandom secureRandom = new SecureRandom();

  @Override
  public String hash(String rawPassword) {
    Objects.requireNonNull(rawPassword, "rawPassword must not be null");
    if (rawPassword.isBlank()) {
      throw new IllegalArgumentException("rawPassword must not be blank");
    }
    byte[] salt = new byte[SALT_BYTES];
    secureRandom.nextBytes(salt);
    String saltHex = HexFormat.of().formatHex(salt);
    String digestHex = digestHex(saltHex, rawPassword);
    return PREFIX + saltHex + "$" + digestHex;
  }

  @Override
  public boolean matches(String rawPassword, String encodedPassword) {
    if (rawPassword == null || encodedPassword == null || !encodedPassword.startsWith(PREFIX)) {
      return false;
    }
    String remainder = encodedPassword.substring(PREFIX.length());
    int separatorIndex = remainder.indexOf('$');
    if (separatorIndex <= 0) {
      return false;
    }
    String saltHex = remainder.substring(0, separatorIndex);
    String expectedDigest = remainder.substring(separatorIndex + 1);
    String actualDigest = digestHex(saltHex, rawPassword);
    return MessageDigest.isEqual(
        expectedDigest.getBytes(StandardCharsets.UTF_8),
        actualDigest.getBytes(StandardCharsets.UTF_8));
  }

  private String digestHex(String saltHex, String rawPassword) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      digest.update(saltHex.getBytes(StandardCharsets.UTF_8));
      byte[] hashed = digest.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hashed);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 algorithm unavailable", e);
    }
  }
}
