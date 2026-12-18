package com.DelayedPay.DelayedPay.billercatalog.api;

import com.DelayedPay.DelayedPay.billercatalog.application.BillerAdminService;
import com.DelayedPay.DelayedPay.billercatalog.domain.Biller;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/billers")
@PreAuthorize("hasRole('ADMIN')")
@Tag(
    name = "Biller Administration",
    description = "Admin biller catalog management; requires ROLE_ADMIN")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class BillerAdminController {

  public record CreateBillerRequest(
      @Schema(
              description = "Unique biller code",
              example = "ELECTROCO",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String code,
      @Schema(
              description = "Display name of the biller",
              example = "ElectroCo",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String name,
      @Schema(
              description = "Biller category",
              example = "ELECTRICITY",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String category,
      @Schema(
              description = "Biller adapter API version",
              example = "v1",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String apiVersion,
      @Schema(
              description = "Fee model: FIXED, PERCENTAGE, or TIERED",
              example = "FIXED",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String feeType) {}

  public record EditBillerRequest(
      @Schema(
              description = "Display name of the biller",
              example = "ElectroCo",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String name,
      @Schema(
              description = "Biller category",
              example = "ELECTRICITY",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String category,
      @Schema(
              description = "Biller adapter API version",
              example = "v1",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String apiVersion) {}

  private final BillerAdminService service;

  public BillerAdminController(BillerAdminService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(
      summary = "List all billers",
      description =
          "Requires ROLE_ADMIN. Returns all configured billers, including disabled ones, for"
              + " administration.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "All billers returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)")
  })
  public List<Biller> listAll() {
    return service.listAll();
  }

  // TODO: replace X-Actor-Id with the authenticated principal once security is wired.
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Add a biller to the catalog",
      description =
          "Requires ROLE_ADMIN and an X-Actor-Id header for audit logging. Returns 201 Created.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Biller created"),
    @ApiResponse(
        responseCode = "400",
        description = "Missing/invalid body, field values, feeType, or X-Actor-Id header"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)"),
    @ApiResponse(responseCode = "409", description = "Biller code already exists")
  })
  public Biller add(
      @Parameter(description = "Actor ID recorded in the audit log") @RequestHeader("X-Actor-Id")
          String actorId,
      @RequestBody CreateBillerRequest r) {
    String code = r.code() == null ? null : r.code().trim().toUpperCase();
    Biller biller = new Biller(code, r.name(), r.category(), r.apiVersion(), true);
    return service.add(actorId, biller, r.feeType());
  }

  @PutMapping("/{code}")
  @Operation(
      summary = "Edit a biller",
      description = "Requires ROLE_ADMIN and an X-Actor-Id header for audit logging.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Biller updated"),
    @ApiResponse(
        responseCode = "400",
        description = "Missing/invalid body, field values, or X-Actor-Id header"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)"),
    @ApiResponse(responseCode = "404", description = "Biller not found")
  })
  public Biller edit(
      @Parameter(description = "Actor ID recorded in the audit log") @RequestHeader("X-Actor-Id")
          String actorId,
      @PathVariable String code,
      @RequestBody EditBillerRequest r) {
    return service.edit(actorId, code.toUpperCase(), r.name(), r.category(), r.apiVersion());
  }

  @PostMapping("/{code}/disable")
  @Operation(
      summary = "Disable a biller",
      description =
          "Requires ROLE_ADMIN and an X-Actor-Id header for audit logging. Disabled billers are"
              + " hidden from the active catalog.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Biller disabled"),
    @ApiResponse(responseCode = "400", description = "Missing X-Actor-Id header"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)"),
    @ApiResponse(responseCode = "404", description = "Biller not found")
  })
  public Biller disable(
      @Parameter(description = "Actor ID recorded in the audit log") @RequestHeader("X-Actor-Id")
          String actorId,
      @PathVariable String code) {
    return service.setActive(actorId, code.toUpperCase(), false);
  }

  @PostMapping("/{code}/enable")
  @Operation(
      summary = "Enable a biller",
      description =
          "Requires ROLE_ADMIN and an X-Actor-Id header for audit logging. Enabled billers appear"
              + " in the active catalog.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Biller enabled"),
    @ApiResponse(responseCode = "400", description = "Missing X-Actor-Id header"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-ADMIN role)"),
    @ApiResponse(responseCode = "404", description = "Biller not found")
  })
  public Biller enable(
      @Parameter(description = "Actor ID recorded in the audit log") @RequestHeader("X-Actor-Id")
          String actorId,
      @PathVariable String code) {
    return service.setActive(actorId, code.toUpperCase(), true);
  }
}
