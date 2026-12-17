package com.DelayedPay.DelayedPay.payment.retry.command;

import com.DelayedPay.DelayedPay.payment.retry.domain.RetryPolicy;

public interface UnknownPaymentRetryCommand {

    record CommandResult(
            RetryPolicy.Outcome outcome, String billerReference, String errorCode, String errorMessage) {}

    CommandResult execute(String paymentReference, String billerCode);
}