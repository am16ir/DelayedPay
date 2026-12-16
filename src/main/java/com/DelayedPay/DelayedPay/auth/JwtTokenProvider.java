package com.DelayedPay.DelayedPay.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Objects;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider {

  private static final String CLAIM_IDENTIFIER = "identifier";
  private static final String CLAIM_ROLE = "role";
  private static final String CLAIM_ACCOUNT_ID = "accountId";

  private final SecretKey signingKey;
  private final long expirationSeconds;
  private final Clock clock;

  public JwtTokenProvider(
      @Value(
              "${delayedpay.security.jwt.secret:DelayedPayCairo2026JwtSigningSecretKeyMustBeAtLeast64CharactersLong!}")
          String secret,
      @Value("${delayedpay.security.jwt.expiration-seconds:3600}") long expirationSeconds,
      Clock clock) {
    Objects.requireNonNull(secret, "JWT secret must not be null");
    byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
    if (keyBytes.length < 32) {
      throw new IllegalArgumentException("JWT secret must be at least 32 bytes for HS256");
    }
    this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    this.expirationSeconds = expirationSeconds;
    this.clock = clock;
  }

  public String generateToken(AuthenticatedPrincipal principal) {
    Objects.requireNonNull(principal, "principal must not be null");
    Instant now = Instant.now(clock);
    Instant expiry = now.plusSeconds(expirationSeconds);

    JwtBuilder builder =
        Jwts.builder()
            .subject(principal.userId().toString())
            .claim(CLAIM_IDENTIFIER, principal.identifier())
            .claim(CLAIM_ROLE, principal.role().name())
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiry))
            .signWith(signingKey);

    if (principal.accountId() != null) {
      builder.claim(CLAIM_ACCOUNT_ID, principal.accountId().toString());
    }

    return builder.compact();
  }

  public AuthenticatedPrincipal parseAndValidate(String token) {
    try {
      Claims claims =
          Jwts.parser()
              .verifyWith(signingKey)
              .clock(() -> Date.from(Instant.now(clock)))
              .build()
              .parseSignedClaims(token)
              .getPayload();

      UUID userId = UUID.fromString(claims.getSubject());
      String identifier = claims.get(CLAIM_IDENTIFIER, String.class);
      Role role = Role.valueOf(claims.get(CLAIM_ROLE, String.class));
      String rawAccountId = claims.get(CLAIM_ACCOUNT_ID, String.class);
      UUID accountId = rawAccountId != null ? UUID.fromString(rawAccountId) : null;

      return new AuthenticatedPrincipal(userId, identifier, role, accountId);
    } catch (JwtException | IllegalArgumentException e) {
      throw new JwtException("Invalid or expired JWT token", e);
    }
  }

  public long getExpirationSeconds() {
    return expirationSeconds;
  }
}
