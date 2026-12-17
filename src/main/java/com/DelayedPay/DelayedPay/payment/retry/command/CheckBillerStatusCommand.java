package com.DelayedPay.DelayedPay.payment.retry.command;

import com.DelayedPay.DelayedPay.billerintegration.BillerAdapterFactory;
import com.DelayedPay.DelayedPay.payment.retry.service.BillerCallTimeoutGuard;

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
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }
}