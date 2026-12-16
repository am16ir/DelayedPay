package com.DelayedPay.DelayedPay.accounts.service;

import com.DelayedPay.DelayedPay.accounts.domain.AccountBlock;
import com.DelayedPay.DelayedPay.accounts.domain.Admin;
import com.DelayedPay.DelayedPay.accounts.domain.BlockType;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.repository.AccountBlockRepository;
import com.DelayedPay.DelayedPay.accounts.repository.AdminRepository;
import com.DelayedPay.DelayedPay.accounts.repository.AgentRepository;
import com.DelayedPay.DelayedPay.accounts.repository.CustomerRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.shared.AccountNotFoundException;
import com.DelayedPay.DelayedPay.shared.AccountStateConflictException;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountBlockService {

  public static final int MIN_REASON_LENGTH = 10;
  public static final int MAX_REASON_LENGTH = 500;

  private final UserRepository userRepository;
  private final CustomerRepository customerRepository;
  private final AgentRepository agentRepository;
  private final AdminRepository adminRepository;
  private final AccountBlockRepository accountBlockRepository;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public AccountBlockService(
      UserRepository userRepository,
      CustomerRepository customerRepository,
      AgentRepository agentRepository,
      AdminRepository adminRepository,
      AccountBlockRepository accountBlockRepository,
      AuditLogger auditLogger,
      Clock clock) {
    this.userRepository = userRepository;
    this.customerRepository = customerRepository;
    this.agentRepository = agentRepository;
    this.adminRepository = adminRepository;
    this.accountBlockRepository = accountBlockRepository;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Transactional
  public AccountBlock blockManually(UUID targetUserId, UUID adminUserId, String reason) {
    Objects.requireNonNull(targetUserId, "targetUserId must not be null");
    Objects.requireNonNull(adminUserId, "adminUserId must not be null");
    String validatedReason = validateReason(reason);

    Instant now = Instant.now(clock);
    verifyActiveUnblockedAdmin(adminUserId, now);

    if (adminUserId.equals(targetUserId)) {
      throw new UnauthorizedOperationException("Administrators cannot manually block themselves");
    }

    User targetUser =
        userRepository
            .findById(targetUserId)
            .orElseThrow(
                () -> new AccountNotFoundException("Target user not found: " + targetUserId));

    verifyBlockableTargetRole(targetUserId);

    if (targetUser.isManuallyBlocked()) {
      throw new AccountStateConflictException(
          "User account is already manually blocked: " + targetUserId);
    }

    targetUser.setManuallyBlocked(true);
    userRepository.saveAndFlush(targetUser);

    AccountBlock block =
        new AccountBlock(
            UUID.randomUUID(),
            targetUserId,
            BlockType.MANUAL,
            validatedReason,
            now,
            null,
            adminUserId.toString());
    AccountBlock savedBlock = accountBlockRepository.saveAndFlush(block);

    auditLogger.record(
        adminUserId.toString(),
        "AccountBlockService",
        "USER",
        targetUserId.toString(),
        "ACCOUNT_MANUALLY_BLOCKED",
        validatedReason);

    return savedBlock;
  }

  @Transactional
  public User unblock(UUID targetUserId, UUID adminUserId, String reason) {
    Objects.requireNonNull(targetUserId, "targetUserId must not be null");
    Objects.requireNonNull(adminUserId, "adminUserId must not be null");
    String validatedReason = validateReason(reason);

    Instant now = Instant.now(clock);
    verifyActiveUnblockedAdmin(adminUserId, now);

    User targetUser =
        userRepository
            .findById(targetUserId)
            .orElseThrow(
                () -> new AccountNotFoundException("Target user not found: " + targetUserId));

    verifyBlockableTargetRole(targetUserId);

    if (!targetUser.isBlocked(now)) {
      throw new AccountStateConflictException(
          "User account is already active and not blocked: " + targetUserId);
    }

    targetUser.setManuallyBlocked(false);
    targetUser.setVelocityBlockedUntil(null);
    User savedUser = userRepository.saveAndFlush(targetUser);

    List<AccountBlock> blocks =
        accountBlockRepository.findByUserIdOrderByCreatedAtDesc(targetUserId);
    for (AccountBlock block : blocks) {
      if (block.getExpiresAt() == null || block.getExpiresAt().isAfter(now)) {
        block.setExpiresAt(now);
        accountBlockRepository.saveAndFlush(block);
      }
    }

    auditLogger.record(
        adminUserId.toString(),
        "AccountBlockService",
        "USER",
        targetUserId.toString(),
        "ACCOUNT_UNBLOCKED",
        validatedReason);

    return savedUser;
  }

  private void verifyActiveUnblockedAdmin(UUID adminUserId, Instant now) {
    Admin admin =
        adminRepository
            .findById(adminUserId)
            .orElseThrow(() ->
                new UnauthorizedOperationException(
                    "Actor is not a registered administrator: " + adminUserId));
    if (!admin.isActive()) {
      throw new UnauthorizedOperationException("Administrator account is inactive: " + adminUserId);
    }
    User adminUser =
        userRepository
            .findById(adminUserId)
            .orElseThrow(() ->
                new UnauthorizedOperationException(
                    "Administrator user record not found: " + adminUserId));
    if (adminUser.isBlocked(now)) {
      throw new UnauthorizedOperationException("Administrator account is blocked: " + adminUserId);
    }
  }

  private void verifyBlockableTargetRole(UUID targetUserId) {
    if (adminRepository.existsById(targetUserId)) {
      throw new UnauthorizedOperationException(
          "Administrative and support accounts cannot be manually blocked or unblocked: "
              + targetUserId);
    }
    boolean isCustomer = customerRepository.existsById(targetUserId);
    boolean isAgent = agentRepository.existsById(targetUserId);
    if (!isCustomer && !isAgent) {
      throw new UnauthorizedOperationException(
          "Target user must be a Customer or Agent account: " + targetUserId);
    }
  }

  private String validateReason(String reason) {
    if (reason == null) {
      throw new IllegalArgumentException("reason must not be null");
    }
    String trimmed = reason.trim();
    if (trimmed.length() < MIN_REASON_LENGTH || trimmed.length() > MAX_REASON_LENGTH) {
      throw new IllegalArgumentException(
          "reason must be between "
              + MIN_REASON_LENGTH
              + " and "
              + MAX_REASON_LENGTH
              + " characters, got length: "
              + trimmed.length());
    }
    return trimmed;
  }
}
