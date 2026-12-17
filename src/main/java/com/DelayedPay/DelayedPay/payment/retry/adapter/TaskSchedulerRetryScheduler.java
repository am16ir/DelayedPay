package com.DelayedPay.DelayedPay.payment.retry.adapter;

import com.DelayedPay.DelayedPay.payment.retry.port.RetrySchedulerPort;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import org.springframework.scheduling.TaskScheduler;

/**
 * In-memory chained retry scheduler. Note: scheduled retries live in memory and do not survive
 * application restarts until backed by a persistent queue.
 */
public class TaskSchedulerRetryScheduler implements RetrySchedulerPort {

    private final TaskScheduler taskScheduler;
    private final ConcurrentHashMap<String, ScheduledFuture<?>> tasks = new ConcurrentHashMap<>();

    public TaskSchedulerRetryScheduler(TaskScheduler taskScheduler) {
        this.taskScheduler = taskScheduler;
    }

    @Override
    public void schedule(String paymentReference, int attemptNumber, Instant runAt, Runnable task) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public void cancel(String paymentReference) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }

    @Override
    public boolean hasScheduledTask(String paymentReference) {
        throw new UnsupportedOperationException("TODO: RED skeleton");
    }
}