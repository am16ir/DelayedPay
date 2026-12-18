package com.DelayedPay.DelayedPay.auth.controller;

import com.DelayedPay.DelayedPay.accounts.service.CustomerRegistrationResult;
import com.DelayedPay.DelayedPay.accounts.service.CustomerRegistrationService;
import com.DelayedPay.DelayedPay.auth.AuthService;
import com.DelayedPay.DelayedPay.auth.AuthTokenResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Customer registration and login endpoints")
public class AuthController {

  private final CustomerRegistrationService customerRegistrationService;
  private final AuthService authService;

  public AuthController(
      CustomerRegistrationService customerRegistrationService, AuthService authService) {
    this.customerRegistrationService = customerRegistrationService;
    this.authService = authService;
  }

  @PostMapping("/register")
  @Operation(
      summary = "Register a new customer",
      description =
          "Public endpoint; no JWT required. Creates a BASIC-tier customer with an EGP wallet and"
              + " returns 201 Created.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Customer registered successfully"),
    @ApiResponse(responseCode = "400", description = "Invalid request body or field values"),
    @ApiResponse(
        responseCode = "409",
        description = "Mobile number or national ID already registered")
  })
  public ResponseEntity<CustomerRegistrationResult> register(
      @RequestBody RegisterCustomerRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    CustomerRegistrationResult result =
        customerRegistrationService.registerCustomer(
            request.fullName(), request.mobileNumber(), request.nationalId(), request.password());
    return ResponseEntity.status(HttpStatus.CREATED).body(result);
  }

  @PostMapping("/login")
  @Operation(
      summary = "Authenticate and obtain a JWT",
      description =
          "Public endpoint; no JWT required. Supports customer mobile numbers, agent codes, and"
              + " admin employee codes. Returns a Bearer JWT for subsequent authenticated calls.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Authentication succeeded; JWT returned"),
    @ApiResponse(responseCode = "400", description = "Invalid request body or blank credentials"),
    @ApiResponse(responseCode = "401", description = "Invalid credentials"),
    @ApiResponse(
        responseCode = "403",
        description = "Account role profile is inactive or the account is blocked")
  })
  public ResponseEntity<AuthTokenResponse> login(@RequestBody LoginRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    AuthTokenResponse response = authService.login(request.identifier(), request.password());
    return ResponseEntity.ok(response);
  }

  public record RegisterCustomerRequest(
      @Schema(
              description = "Customer full name",
              example = "Ahmed Ali",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String fullName,
      @Schema(
              description = "11-digit Egyptian mobile number",
              example = "01012345678",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String mobileNumber,
      @Schema(
              description = "14-digit Egyptian national ID",
              example = "30001010100010",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String nationalId,
      @Schema(
              description = "Password of at least 8 characters",
              example = "Password123",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String password) {}

  public record LoginRequest(
      @Schema(
              description = "Customer mobile number, agent code, or admin employee code",
              example = "01012345678",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String identifier,
      @Schema(
              description = "Account password",
              example = "Password123",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String password) {}
}
