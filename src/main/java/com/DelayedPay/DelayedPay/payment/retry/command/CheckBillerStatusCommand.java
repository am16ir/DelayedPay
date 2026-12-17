package com.DelayedPay.DelayedPay.payment.retry.command;

import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;
import com.DelayedPay.DelayedPay.payment.retry.service.BillerCallTimeoutGuard;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.util.Objects;

public class CheckBillerStatusCommand implements UnknownPaymentRetryCommand {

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

    BillerAdapter adapter = billerAdapterFactory.getAdapter(billerCode);
    BillerPaymentResponse response =
        timeoutGuard.execute(billerCode, () -> adapter.checkStatus(paymentReference));

    RetryPolicy.Outcome outcome = RetryPolicy.classify(response);
    if (response == null) {
      return new CommandResult(outcome, null, null, "Empty response from biller");
    }
    return new CommandResult(
        outcome, response.billerReference(), response.errorCode(), response.errorMessage());
  }
}
