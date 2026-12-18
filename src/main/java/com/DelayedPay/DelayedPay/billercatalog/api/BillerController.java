package com.DelayedPay.DelayedPay.billercatalog.api;

import com.DelayedPay.DelayedPay.billercatalog.domain.BillerCatalog;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerInputField;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerView;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/billers")
@Tag(
    name = "Biller Catalog",
    description = "Active biller catalog, biller details, and input schemas")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class BillerController {

  private final BillerCatalog catalog;

  public BillerController(BillerCatalog catalog) {
    this.catalog = catalog;
  }

  @GetMapping
  @Operation(
      summary = "List active billers",
      description =
          "Requires any authenticated JWT (no specific role enforced by SecurityConfig). Returns"
              + " only enabled billers with their dynamic input field schemas and active promo"
              + " badge.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Active billers returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
  })
  public List<BillerView> listActiveBillers() {
    return catalog.getActiveBillerCatalog();
  }

  @GetMapping("/{code}")
  @Operation(
      summary = "Get an active biller by code",
      description =
          "Requires any authenticated JWT (no specific role enforced by SecurityConfig). Returns"
              + " 404 for unknown billers and 409 for disabled billers.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Biller returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "404", description = "Biller not found"),
    @ApiResponse(responseCode = "409", description = "Biller is disabled")
  })
  public BillerView getBiller(@PathVariable String code) {
    return catalog.getBillerView(code.toUpperCase());
  }

  @ExceptionHandler(BillerNotFoundException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  public String notFound(BillerNotFoundException e) {
    return e.getMessage();
  }

  @ExceptionHandler(BillerDisabledException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  public String disabled(BillerDisabledException e) {
    return e.getMessage();
  }

  @GetMapping("/{code}/fields")
  @Operation(
      summary = "Get a biller's dynamic input fields",
      description =
          "Requires any authenticated JWT (no specific role enforced by SecurityConfig). Returns"
              + " the input field definitions for an enabled biller.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Biller input fields returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "404", description = "Biller not found"),
    @ApiResponse(responseCode = "409", description = "Biller is disabled")
  })
  public List<BillerInputField> getInputFields(@PathVariable String code) {
    return catalog.getInputFields(code.toUpperCase());
  }
}
