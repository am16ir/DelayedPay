package com.DelayedPay.DelayedPay.accounts.controller;

import com.DelayedPay.DelayedPay.accounts.domain.AccountBlock;
import com.DelayedPay.DelayedPay.accounts.domain.BlockType;
import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntry;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.service.AccountBlockService;
import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(
    name = "Account Administration",
    description = "Admin account block and ledger reversal endpoints")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class AccountAdminController {

  private final AccountBlockService accountBlockService;
  private final WalletOperations walletOperations;

  public AccountAdminController(
      AccountBlockService accountBlockService, WalletOperations walletOperations) {
    this.accountBlockService = accountBlockService;
    this.walletOperations = walletOperations;
  }

  @PostMapping("/users/{id}/block")
  @Operation(
      summary = "Manually block a user account",
      description =
          "Requires ROLE_ADMIN. Blocks a customer or agent account for at least 10 characters of"
              + " reason text. Admins cannot block themselves or other admin/support accounts.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "User manually blocked"),
    @ApiResponse(
        responseCode = "400",
        description = "Malformed user ID, missing body, or invalid reason"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description =
            "Forbidden (non-ADMIN role, inactive/blocked admin, self-block, or non-customer/agent target)"),
    @ApiResponse(responseCode = "404", description = "Target user not found"),
    @ApiResponse(responseCode = "409", description = "User is already manually blocked")
  })
  public ResponseEntity<AccountBlockResponse> blockUser(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("id") UUID id,
      @RequestBody ReasonRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    AccountBlock block =
        accountBlockService.blockManually(id, principal.userId(), request.reason());
    return ResponseEntity.ok(AccountBlockResponse.from(block));
  }

  @PostMapping("/users/{id}/unblock")
  @Operation(
      summary = "Manually unblock a user account",
      description =
          "Requires ROLE_ADMIN. Clears manual and velocity blocks for a currently blocked"
              + " customer or agent account.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "User unblocked"),
    @ApiResponse(
        responseCode = "400",
        description = "Malformed user ID, missing body, or invalid reason"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description =
            "Forbidden (non-ADMIN role, inactive/blocked admin, or non-customer/agent target)"),
    @ApiResponse(responseCode = "404", description = "Target user not found"),
    @ApiResponse(responseCode = "409", description = "User is not currently blocked")
  })
  public ResponseEntity<UserBlockStatusResponse> unblockUser(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("id") UUID id,
      @RequestBody ReasonRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    User unblocked = accountBlockService.unblock(id, principal.userId(), request.reason());
    return ResponseEntity.ok(
        new UserBlockStatusResponse(
            unblocked.getUserId(),
            unblocked.isManuallyBlocked(),
            unblocked.getVelocityBlockedUntil()));
  }

  @PostMapping("/ledger-entries/{id}/reverse")
  @Operation(
      summary = "Reverse a ledger entry",
      description =
          "Requires ROLE_ADMIN. Creates an offsetting ledger entry for an original entry that has"
              + " not already been reversed. Returns 201 Created.")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Reversal ledger entry created"),
    @ApiResponse(
        responseCode = "400",
        description = "Malformed ledger entry ID, missing body, or blank reason"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(
        responseCode = "403",
        description = "Forbidden (non-ADMIN role or inactive/blocked admin)"),
    @ApiResponse(
        responseCode = "409",
        description = "Ledger entry not found or has already been reversed"),
    @ApiResponse(
        responseCode = "422",
        description = "Insufficient available balance for the reversal debit")
  })
  public ResponseEntity<LedgerEntryResponse> reverseLedgerEntry(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("id") UUID id,
      @RequestBody ReasonRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    LedgerEntry reversal = walletOperations.reverseEntry(id, principal.userId(), request.reason());
    return ResponseEntity.status(HttpStatus.CREATED).body(LedgerEntryResponse.from(reversal));
  }

  public record ReasonRequest(
      @Schema(
              description =
                  "Reason for the administrative action (10-500 characters for block/unblock,"
                      + " non-blank for ledger reversal)",
              example = "Suspected fraudulent activity",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String reason) {}

  public record AccountBlockResponse(
      UUID blockId,
      UUID userId,
      BlockType type,
      String reason,
      Instant createdAt,
      Instant expiresAt,
      String createdBy) {

    public static AccountBlockResponse from(AccountBlock block) {
      return new AccountBlockResponse(
          block.getBlockId(),
          block.getUserId(),
          block.getType(),
          block.getReason(),
          block.getCreatedAt(),
          block.getExpiresAt(),
          block.getCreatedBy());
    }
  }

  public record UserBlockStatusResponse(
      UUID userId, boolean manuallyBlocked, Instant velocityBlockedUntil) {}

  public record LedgerEntryResponse(
      UUID entryId,
      UUID accountId,
      UUID transactionId,
      UUID reversalOfEntryId,
      String type,
      EntryDirection direction,
      BigDecimal amount,
      Instant createdAt) {

    public static LedgerEntryResponse from(LedgerEntry entry) {
      return new LedgerEntryResponse(
          entry.getEntryId(),
          entry.getAccountId(),
          entry.getTransactionId(),
          entry.getReversalOfEntryId(),
          entry.getType(),
          entry.getDirection(),
          entry.getAmount(),
          entry.getCreatedAt());
    }
  }
}
