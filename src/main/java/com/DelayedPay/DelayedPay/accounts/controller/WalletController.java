package com.DelayedPay.DelayedPay.accounts.controller;

import com.DelayedPay.DelayedPay.accounts.domain.Transaction;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionStatus;
import com.DelayedPay.DelayedPay.accounts.domain.TransactionType;
import com.DelayedPay.DelayedPay.accounts.domain.Wallet;
import com.DelayedPay.DelayedPay.accounts.domain.WalletBalance;
import com.DelayedPay.DelayedPay.accounts.repository.WalletRepository;
import com.DelayedPay.DelayedPay.accounts.service.WalletOperations;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.shared.AccountNotFoundException;
import com.DelayedPay.DelayedPay.shared.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wallets")
@PreAuthorize("hasRole('CUSTOMER')")
@Tag(name = "Wallet", description = "Customer wallet balance and transaction history endpoints")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class WalletController {

  private final WalletRepository walletRepository;
  private final WalletOperations walletOperations;

  public WalletController(WalletRepository walletRepository, WalletOperations walletOperations) {
    this.walletRepository = walletRepository;
    this.walletOperations = walletOperations;
  }

  @GetMapping("/me/balance")
  @Operation(
      summary = "Get my wallet balance",
      description =
          "Requires ROLE_CUSTOMER. Returns available and held balances for the caller's wallet.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Wallet balance returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-CUSTOMER role)"),
    @ApiResponse(responseCode = "404", description = "Customer wallet not found")
  })
  public ResponseEntity<WalletBalanceResponse> getMyBalance(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    Wallet wallet = resolveCustomerWallet(principal.userId());
    WalletBalance balance = walletOperations.getBalance(wallet.getAccountId());
    return ResponseEntity.ok(
        new WalletBalanceResponse(
            wallet.getAccountId(),
            wallet.getWalletId(),
            "EGP",
            balance.availableBalance(),
            balance.heldBalance()));
  }

  @GetMapping("/me/transactions")
  @Operation(
      summary = "List my wallet transactions",
      description =
          "Requires ROLE_CUSTOMER. Returns paginated transaction history with optional type and"
              + " time-range filters.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Transaction page returned"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid page, type, timestamp, or time range parameters"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT"),
    @ApiResponse(responseCode = "403", description = "Forbidden (non-CUSTOMER role)"),
    @ApiResponse(
        responseCode = "404",
        description = "Customer wallet or financial account not found")
  })
  public ResponseEntity<PagedTransactionsResponse> getMyTransactions(
      @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam(required = false) TransactionType type,
      @RequestParam(required = false) Instant from,
      @RequestParam(required = false) Instant to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    if (page < 0) {
      throw new IllegalArgumentException("page must be greater than or equal to 0");
    }
    Wallet wallet = resolveCustomerWallet(principal.userId());
    Page<Transaction> txPage =
        walletOperations.getTransactionHistory(
            wallet.getAccountId(), type, from, to, PageRequest.of(page, size));

    List<TransactionItemResponse> items =
        txPage.getContent().stream().map(TransactionItemResponse::from).toList();
    return ResponseEntity.ok(
        new PagedTransactionsResponse(
            items,
            txPage.getNumber(),
            txPage.getSize(),
            txPage.getTotalElements(),
            txPage.getTotalPages()));
  }

  private Wallet resolveCustomerWallet(UUID customerId) {
    return walletRepository
        .findByCustomerId(customerId)
        .orElseThrow(
            () -> new AccountNotFoundException("Wallet not found for customer: " + customerId));
  }

  public record WalletBalanceResponse(
      UUID accountId,
      UUID walletId,
      String currency,
      BigDecimal availableBalance,
      BigDecimal heldBalance) {}

  public record TransactionItemResponse(
      UUID transactionId,
      UUID accountId,
      TransactionType transactionType,
      String idempotencyKey,
      BigDecimal principalAmount,
      BigDecimal feeAmount,
      BigDecimal totalAmount,
      TransactionStatus status,
      Instant createdAt) {

    public static TransactionItemResponse from(Transaction tx) {
      return new TransactionItemResponse(
          tx.getTransactionId(),
          tx.getAccountId(),
          tx.getTransactionType(),
          tx.getIdempotencyKey(),
          tx.getPrincipalAmount(),
          tx.getFeeAmount(),
          tx.getTotalAmount(),
          tx.getStatus(),
          tx.getCreatedAt());
    }
  }

  public record PagedTransactionsResponse(
      List<TransactionItemResponse> content,
      int page,
      int size,
      long totalElements,
      int totalPages) {}
}
