package com.DelayedPay.DelayedPay.auth.controller;

import com.DelayedPay.DelayedPay.accounts.service.CustomerRegistrationResult;
import com.DelayedPay.DelayedPay.accounts.service.CustomerRegistrationService;
import com.DelayedPay.DelayedPay.auth.AuthService;
import com.DelayedPay.DelayedPay.auth.AuthTokenResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final CustomerRegistrationService customerRegistrationService;
  private final AuthService authService;

  public AuthController(
      CustomerRegistrationService customerRegistrationService, AuthService authService) {
    this.customerRegistrationService = customerRegistrationService;
    this.authService = authService;
  }

  @PostMapping("/register")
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
  public ResponseEntity<AuthTokenResponse> login(@RequestBody LoginRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    AuthTokenResponse response = authService.login(request.identifier(), request.password());
    return ResponseEntity.ok(response);
  }

  public record RegisterCustomerRequest(
      String fullName, String mobileNumber, String nationalId, String password) {}

  public record LoginRequest(String identifier, String password) {}
}
