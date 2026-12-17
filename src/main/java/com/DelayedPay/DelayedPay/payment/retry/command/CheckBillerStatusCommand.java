package com.DelayedPay.DelayedPay.payment.retry.command;

import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.service.BillerCallTimeoutGuard;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CheckBillerStatusCommand implements UnknownPaymentRetryCommand {

  private static final Logger log = LoggerFactory.getLogger(CheckBillerStatusCommand.class);

  private final BillerAdapterFactory billerAdapterFactory;
  private final BillerCallTimeoutGuard timeoutGuard;

  public CheckBillerStatusCommand(
      BillerAdapterFactory billerAdapterFactory, BillerCallTimeoutGuard timeoutGuard) {
    this.billerAdapterFactory = billerAdapterFactory;
    this.timeoutGuard = timeoutGuard;
  }

  @Override
  public CommandResult execute(String paymentReference, String billerCode) {
    Objects.requireNonNull(paymentReference, "paymentReference must not be null");
    Objects.requireNonNull(billerCode, "billerCode must not be null");

    try {
      BillerAdapter adapter = billerAdapterFactory.getAdapter(billerCode);
      BillerPaymentResponse response =
          timeoutGuard.execute(billerCode, () -> adapter.checkStatus(paymentReference));

      RetryPolicy.Outcome outcome = RetryPolicy.classify(response);
      if (response == null) {
        return new CommandResult(outcome, null, null, "Empty response from biller");
      }
      return new CommandResult(
          outcome, response.billerReference(), response.errorCode(), response.errorMessage());
    } catch (RuntimeException ex) {
      log.error(
          "Failed to check biller status for payment {} at biller {}",
          paymentReference,
          billerCode,
          ex);
      String message =
          ex.getMessage() == null || ex.getMessage().isBlank()
              ? "Biller status check failed"
              : ex.getMessage();
      return new CommandResult(
          RetryPolicy.Outcome.STILL_UNKNOWN,
          null,
          "BILLER_ERROR",
          RetryPolicy.truncate(message, RetryPolicy.MAX_REASON_LENGTH));
    }
  }
}
