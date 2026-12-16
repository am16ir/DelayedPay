package com.DelayedPay.DelayedPay.shared;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private final Clock clock;

  public GlobalExceptionHandler(Clock clock) {
    this.clock = clock;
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
    return build(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage(), request);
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
