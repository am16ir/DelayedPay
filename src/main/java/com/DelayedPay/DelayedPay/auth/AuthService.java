package com.DelayedPay.DelayedPay.auth;

import com.DelayedPay.DelayedPay.accounts.domain.Admin;
import com.DelayedPay.DelayedPay.accounts.domain.Agent;
import com.DelayedPay.DelayedPay.accounts.domain.Customer;
import com.DelayedPay.DelayedPay.accounts.domain.PosTerminal;
import com.DelayedPay.DelayedPay.accounts.domain.User;
import com.DelayedPay.DelayedPay.accounts.domain.Wallet;
import com.DelayedPay.DelayedPay.accounts.repository.AdminRepository;
import com.DelayedPay.DelayedPay.accounts.repository.AgentRepository;
import com.DelayedPay.DelayedPay.accounts.repository.CustomerRepository;
import com.DelayedPay.DelayedPay.accounts.repository.PosTerminalRepository;
import com.DelayedPay.DelayedPay.accounts.repository.UserRepository;
import com.DelayedPay.DelayedPay.accounts.repository.WalletRepository;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.shared.PasswordHasher;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

  private static final String SUPPORT_ROLE_SCOPE = "SUPPORT";

  private final UserRepository userRepository;
  private final CustomerRepository customerRepository;
  private final AgentRepository agentRepository;
  private final AdminRepository adminRepository;
  private final WalletRepository walletRepository;
  private final PosTerminalRepository posTerminalRepository;
  private final PasswordHasher passwordHasher;
  private final JwtTokenProvider jwtTokenProvider;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public AuthService(
      UserRepository userRepository,
      CustomerRepository customerRepository,
      AgentRepository agentRepository,
      AdminRepository adminRepository,
      WalletRepository walletRepository,
      PosTerminalRepository posTerminalRepository,
      PasswordHasher passwordHasher,
      JwtTokenProvider jwtTokenProvider,
      AuditLogger auditLogger,
      Clock clock) {
    this.userRepository = userRepository;
    this.customerRepository = customerRepository;
    this.agentRepository = agentRepository;
    this.adminRepository = adminRepository;
    this.walletRepository = walletRepository;
    this.posTerminalRepository = posTerminalRepository;
    this.passwordHasher = passwordHasher;
    this.jwtTokenProvider = jwtTokenProvider;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Transactional
  public AuthTokenResponse login(String identifier, String rawPassword) {
    if (identifier == null || identifier.isBlank()) {
      throw new IllegalArgumentException("identifier must not be blank");
    }
    if (rawPassword == null || rawPassword.isBlank()) {
      throw new IllegalArgumentException("password must not be blank");
    }

    String trimmedIdentifier = identifier.trim();
    Instant now = Instant.now(clock);

    ResolvedAccount resolved =
        resolveCustomer(trimmedIdentifier)
            .or(() -> resolveAgent(trimmedIdentifier))
            .or(() -> resolveAdmin(trimmedIdentifier))
            .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

    User user =
        userRepository
            .findById(resolved.userId())
            .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

    if (!passwordHasher.matches(rawPassword, user.getPasswordHash())) {
      throw new BadCredentialsException("Invalid credentials");
    }

    if (!resolved.roleProfileActive()) {
      throw new UnauthorizedOperationException(
          "Account role profile is inactive for identifier: " + trimmedIdentifier);
    }

    if (user.isBlocked(now)) {
      throw new UnauthorizedOperationException("Account is blocked for user: " + user.getUserId());
    }

    AuthenticatedPrincipal principal =
        new AuthenticatedPrincipal(
            user.getUserId(), trimmedIdentifier, resolved.role(), resolved.accountId());
    String token = jwtTokenProvider.generateToken(principal);

    auditLogger.record(
        user.getUserId().toString(),
        "AuthService",
        "USER",
        user.getUserId().toString(),
        "LOGIN_SUCCESS",
        "Issued " + resolved.role().authority() + " JWT for identifier " + trimmedIdentifier);

    return new AuthTokenResponse(
        token,
        "Bearer",
        jwtTokenProvider.getExpirationSeconds(),
        principal.userId(),
        principal.identifier(),
        principal.role(),
        principal.accountId());
  }

  private Optional<ResolvedAccount> resolveCustomer(String mobileNumber) {
    Optional<Customer> customerOpt = customerRepository.findByMobileNumber(mobileNumber);
    if (customerOpt.isEmpty()) {
      return Optional.empty();
    }
    UUID userId = customerOpt.get().getUserId();
    UUID accountId =
        walletRepository.findByCustomerId(userId).map(Wallet::getAccountId).orElse(null);
    return Optional.of(new ResolvedAccount(userId, Role.CUSTOMER, true, accountId));
  }

  private Optional<ResolvedAccount> resolveAgent(String agentCode) {
    Optional<Agent> agentOpt = agentRepository.findByAgentCode(agentCode);
    if (agentOpt.isEmpty()) {
      return Optional.empty();
    }
    Agent agent = agentOpt.get();
    UUID accountId =
        posTerminalRepository.findByAgentId(agent.getUserId()).stream()
            .filter(PosTerminal::isActive)
            .map(PosTerminal::getAccountId)
            .findFirst()
            .orElse(null);
    return Optional.of(
        new ResolvedAccount(agent.getUserId(), Role.AGENT, agent.isActive(), accountId));
  }

  private Optional<ResolvedAccount> resolveAdmin(String employeeCode) {
    Optional<Admin> adminOpt = adminRepository.findByEmployeeCode(employeeCode);
    if (adminOpt.isEmpty()) {
      return Optional.empty();
    }
    Admin admin = adminOpt.get();
    Role role =
        SUPPORT_ROLE_SCOPE.equalsIgnoreCase(admin.getRoleScope().trim())
            ? Role.SUPPORT
            : Role.ADMIN;
    return Optional.of(new ResolvedAccount(admin.getUserId(), role, admin.isActive(), null));
  }

  private record ResolvedAccount(
      UUID userId, Role role, boolean roleProfileActive, UUID accountId) {}
}
