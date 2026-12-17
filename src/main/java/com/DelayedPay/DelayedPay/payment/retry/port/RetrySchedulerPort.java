package com.DelayedPay.DelayedPay.payment.retry.port;

import java.time.Instant;

public interface RetrySchedulerPort {

    void schedule(String paymentReference, int attemptNumber, Instant runAt, Runnable task);

    void cancel(String paymentReference);

    boolean hasScheduledTask(String paymentReference);
}