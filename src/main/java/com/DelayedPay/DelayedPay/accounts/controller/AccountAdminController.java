package com.DelayedPay.DelayedPay.accounts.controller;

import com.DelayedPay.DelayedPay.accounts.domain.AccountBlock;
import com.DelayedPay.DelayedPay.accounts.domain.BlockType;
import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntry;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.service.AccountBlockService;
import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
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
public class AccountAdminController {

  private final AccountBlockService accountBlockService;
  private final WalletOperations walletOperations;

  public AccountAdminController(
      AccountBlockService accountBlockService, WalletOperations walletOperations) {
    this.accountBlockService = accountBlockService;
    this.walletOperations = walletOperations;
  }

  @PostMapping("/users/{id}/block")
  public ResponseEntity<AccountBlockResponse> blockUser(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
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
  public ResponseEntity<UserBlockStatusResponse> unblockUser(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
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
  public ResponseEntity<LedgerEntryResponse> reverseLedgerEntry(
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable("id") UUID id,
      @RequestBody ReasonRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Request body must not be null");
    }
    LedgerEntry reversal = walletOperations.reverseEntry(id, principal.userId(), request.reason());
    return ResponseEntity.status(HttpStatus.CREATED).body(LedgerEntryResponse.from(reversal));
  }

  public record ReasonRequest(String reason) {}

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
