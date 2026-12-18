package com.DelayedPay.DelayedPay.fraud.api;

import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.fraud.application.LimitConfigAdminService;
import com.DelayedPay.DelayedPay.fraud.application.VelocityConfigAdminService;
import com.DelayedPay.DelayedPay.fraud.config.VelocityConfig;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfig;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(
    name = "Fraud Configuration Administration",
    description = "Runtime payment limit and velocity configuration; requires ROLE_ADMIN")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class FraudConfigAdminController {

  private final LimitConfigAdminService limitConfigService;
  private final VelocityConfigAdminService velocityConfigService;

  public FraudConfigAdminController(
      LimitConfigAdminService limitConfigService,
      VelocityConfigAdminService velocityConfigService) {
    this.limitConfigService = limitConfigService;
    this.velocityConfigService = velocityConfigService;
  }

  @GetMapping("/limit-config")
  @Operation(
      summary = "Get the current payment limit configuration",
      description =
          "Requires ROLE_ADMIN. Returns single-payment, Basic/Verified daily, and POS terminal"
              + " daily limits.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Current limit configuration returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)")
  })
  public LimitConfig getLimitConfig() {
    return limitConfigService.current();
  }

  @PutMapping("/limit-config")
  @Operation(
      summary = "Update payment limit configuration",
      description =
          "Requires ROLE_ADMIN. Validates and persists single-payment and daily limits. The change"
              + " applies to subsequent payments immediately and is recorded in the append-only"
              + " audit log with before/after values.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Limit configuration updated"),
    @ApiResponse(
        responseCode = "400",
        description = "Missing/invalid values or inconsistent min/max or daily limit ranges"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)")
  })
  public LimitConfig updateLimitConfig(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody LimitConfig request) {
    return limitConfigService.update(principal.userId(), request);
  }

  @GetMapping("/velocity-config")
  @Operation(
      summary = "Get the current velocity configuration",
      description =
          "Requires ROLE_ADMIN. Returns max attempts, sliding window seconds, and block minutes.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Current velocity configuration returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)")
  })
  public VelocityConfig getVelocityConfig() {
    return velocityConfigService.current();
  }

  @PutMapping("/velocity-config")
  @Operation(
      summary = "Update velocity configuration",
      description =
          "Requires ROLE_ADMIN. Validates and persists velocity attempt thresholds and block"
              + " duration. The change applies to subsequent attempts immediately and is recorded"
              + " in the append-only audit log with before/after values.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Velocity configuration updated"),
    @ApiResponse(
        responseCode = "400",
        description = "maxAttempts, windowSeconds, and blockMinutes must all be greater than zero"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)")
  })
  public VelocityConfig updateVelocityConfig(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody VelocityConfig request) {
    return velocityConfigService.update(principal.userId(), request);
  }
}
