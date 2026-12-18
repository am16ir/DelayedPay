package com.DelayedPay.DelayedPay.fees.api;

import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.fees.application.FeeConfigAdminService;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfig;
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
@RequestMapping("/api/v1/admin/fee-config")
@PreAuthorize("hasRole('ADMIN')")
@Tag(
    name = "Fee Configuration Administration",
    description = "Runtime fee, promotion, and commission configuration; requires ROLE_ADMIN")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class FeeConfigAdminController {

  private final FeeConfigAdminService service;

  public FeeConfigAdminController(FeeConfigAdminService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(
      summary = "Get the current fee configuration",
      description =
          "Requires ROLE_ADMIN. Returns the active fee, promotional, and commission settings.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Current fee configuration returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)")
  })
  public FeeConfig get() {
    return service.current();
  }

  @PutMapping
  @Operation(
      summary = "Update fee configuration",
      description =
          "Requires ROLE_ADMIN. Validates and persists fee rules, promotional biller dates (at most"
              + " one promo biller), and the agent commission rate. The change applies to"
              + " subsequent inquiries and payments immediately and is recorded in the append-only"
              + " audit log with before/after values. In-progress payments keep their stored fee"
              + " snapshot.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Fee configuration updated"),
    @ApiResponse(
        responseCode = "400",
        description =
            "Missing/invalid values, invalid promo dates, unknown promo biller, or invalid"
                + " commission rate"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)")
  })
  public FeeConfig update(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody FeeConfig request) {
    return service.update(principal.userId(), request);
  }
}
