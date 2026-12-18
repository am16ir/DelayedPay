package com.DelayedPay.DelayedPay.shared;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerAlreadyExistsException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillerUnavailableException;
import com.DelayedPay.DelayedPay.payment.domain.InvalidPaymentReferenceException;
import com.DelayedPay.DelayedPay.payment.domain.PaymentNotFoundException;
import com.DelayedPay.DelayedPay.payment.service.PaymentHistoryService;
import com.DelayedPay.DelayedPay.reconciliation.domain.InvalidSettlementFileException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final String SUPPORT_SEARCH_PATH = "/api/v1/support/payments/";

  private final Clock clock;
  private final AuditLogger auditLogger;
  private final ObjectProvider<PlatformTransactionManager> transactionManagers;

  public GlobalExceptionHandler(
      Clock clock,
      AuditLogger auditLogger,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    this.clock = clock;
    this.auditLogger = auditLogger;
    this.transactionManagers = transactionManagers;
  }

  @ExceptionHandler({
    IllegalArgumentException.class,
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class,
    MissingServletRequestParameterException.class
  })
  public ResponseEntity<ApiErrorResponse> handleBadRequest(
      Exception ex, HttpServletRequest request) {
    return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", ex.getMessage(), request);
  }

  @ExceptionHandler(BadCredentialsException.class)
  public ResponseEntity<ApiErrorResponse> handleBadCredentials(
      BadCredentialsException ex, HttpServletRequest request) {
    return build(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", ex.getMessage(), request);
  }

  @ExceptionHandler({UnauthorizedOperationException.class, AccessDeniedException.class})
  public ResponseEntity<ApiErrorResponse> handleForbidden(
      Exception ex, HttpServletRequest request) {
    if (ex instanceof AccessDeniedException) {
      auditDeniedSupportSearch(request);
    }
    return build(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage(), request);
  }

  @ExceptionHandler(InvalidPaymentReferenceException.class)
  public ResponseEntity<ApiErrorResponse> handleInvalidPaymentReference(
      InvalidPaymentReferenceException ex, HttpServletRequest request) {
    return build(HttpStatus.BAD_REQUEST, "INVALID_REFERENCE", ex.getMessage(), request);
  }

  @ExceptionHandler(InvalidSettlementFileException.class)
  public ResponseEntity<ApiErrorResponse> handleInvalidSettlementFile(
      InvalidSettlementFileException ex, HttpServletRequest request) {
    return build(HttpStatus.BAD_REQUEST, "INVALID_SETTLEMENT_FILE", ex.getMessage(), request);
  }

  @ExceptionHandler(BillerNotFoundException.class)
  public ResponseEntity<ApiErrorResponse> handleBillerNotFound(
      BillerNotFoundException ex, HttpServletRequest request) {
    return build(HttpStatus.NOT_FOUND, "BILLER_NOT_FOUND", ex.getMessage(), request);
  }

  @ExceptionHandler(BillerDisabledException.class)
  public ResponseEntity<ApiErrorResponse> handleBillerDisabled(
      BillerDisabledException ex, HttpServletRequest request) {
    return build(HttpStatus.CONFLICT, "BILLER_DISABLED", ex.getMessage(), request);
  }

  @ExceptionHandler(BillerAlreadyExistsException.class)
  public ResponseEntity<ApiErrorResponse> handleBillerAlreadyExists(
      BillerAlreadyExistsException ex, HttpServletRequest request) {
    return build(HttpStatus.CONFLICT, "BILLER_ALREADY_EXISTS", ex.getMessage(), request);
  }

  @ExceptionHandler(BillerUnavailableException.class)
  public ResponseEntity<ApiErrorResponse> handleBillerUnavailable(
      BillerUnavailableException ex, HttpServletRequest request) {
    return build(HttpStatus.SERVICE_UNAVAILABLE, "BILLER_UNAVAILABLE", ex.getMessage(), request);
  }

  @ExceptionHandler(PaymentNotFoundException.class)
  public ResponseEntity<ApiErrorResponse> handlePaymentNotFound(
      PaymentNotFoundException ex, HttpServletRequest request) {
    return build(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", ex.getMessage(), request);
  }

  @ExceptionHandler(AccountNotFoundException.class)
  public ResponseEntity<ApiErrorResponse> handleNotFound(
      AccountNotFoundException ex, HttpServletRequest request) {
    return build(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage(), request);
  }

  @ExceptionHandler({
    DuplicateCustomerException.class,
    AccountStateConflictException.class,
    InvalidHoldStateException.class,
    LedgerReversalException.class
  })
  public ResponseEntity<ApiErrorResponse> handleConflict(
      RuntimeException ex, HttpServletRequest request) {
    return build(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage(), request);
  }

  @ExceptionHandler({
    InsufficientBalanceException.class,
    LimitExceededException.class,
    SimulatedCardDeclinedException.class
  })
  public ResponseEntity<ApiErrorResponse> handleUnprocessableEntity(
      RuntimeException ex, HttpServletRequest request) {
    return build(HttpStatusCode.valueOf(422), "UNPROCESSABLE_ENTITY", ex.getMessage(), request);
  }

  private void auditDeniedSupportSearch(HttpServletRequest request) {
    String reference = extractSupportSearchReference(request);
    if (reference == null) {
      return;
    }

    String actorId = "anonymous";
    String role = "ANONYMOUS";
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null && authentication.isAuthenticated()) {
      Object principal = authentication.getPrincipal();
      if (principal instanceof AuthenticatedPrincipal authenticatedPrincipal) {
        actorId = authenticatedPrincipal.userId().toString();
        role = authenticatedPrincipal.role().name();
      } else {
        actorId = authentication.getName();
        role =
            authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.joining(","));
      }
    }

    String details =
        "Denied payment search for reference=" + reference + " role=" + role + " result=FORBIDDEN";
    String finalActorId = actorId;
    Runnable auditAction =
        () ->
            auditLogger.record(
                finalActorId,
                "GlobalExceptionHandler",
                PaymentHistoryService.TARGET_ENTITY_TYPE,
                reference,
                PaymentHistoryService.SEARCH_FORBIDDEN,
                details);

    PlatformTransactionManager transactionManager = transactionManagers.getIfAvailable();
    if (transactionManager == null) {
      auditAction.run();
      return;
    }
    TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
    transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    transactionTemplate.executeWithoutResult(status -> auditAction.run());
  }

  private static String extractSupportSearchReference(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String contextPath = request.getContextPath();
    if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
      uri = uri.substring(contextPath.length());
    }
    if (!uri.startsWith(SUPPORT_SEARCH_PATH)) {
      return null;
    }
    String rawReference = uri.substring(SUPPORT_SEARCH_PATH.length());
    if (rawReference.isEmpty() || rawReference.contains("/")) {
      return null;
    }
    return URLDecoder.decode(rawReference, StandardCharsets.UTF_8);
  }

  private ResponseEntity<ApiErrorResponse> build(
      HttpStatusCode status, String errorCode, String message, HttpServletRequest request) {
    ApiErrorResponse body =
        new ApiErrorResponse(
            Instant.now(clock),
            status.value(),
            errorCode,
            message != null ? message : errorCode,
            request.getRequestURI());
    return ResponseEntity.status(status).body(body);
  }
}
