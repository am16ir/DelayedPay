package com.DelayedPay.DelayedPay.payment.retry.service;

import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.beans.factory.DisposableBean;

public class BillerCallTimeoutGuard implements DisposableBean {

    public static final String BILLER_TIMEOUT_ERROR_CODE = "BILLER_TIMEOUT";
    public static final String BILLER_BUSY_ERROR_CODE = "BILLER_CONCURRENCY_LIMIT";

    private final Duration timeout;
    private final int maxConcurrencyPerBiller;

    public BillerCallTimeoutGuard(Duration timeout, int maxConcurrencyPerBiller) {
        this.timeout = timeout;
        this.maxConcurrencyPerBiller = maxConcurrencyPerBiller;
    }

    public BillerPaymentResponse execute(String billerCode, Supplier<BillerPaymentResponse> call) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public void destroy() {
        // Cleanup implemented in GREEN phase.
    }
}