package com.DelayedPay.DelayedPay.payment.retry.adapter;

import com.DelayedPay.DelayedPay.payment.retry.port.RetrySchedulerPort;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;

/**
 * In-memory chained retry scheduler. Note: scheduled retries live in memory and do not survive
 * application restarts until backed by a persistent queue.
 */
public class TaskSchedulerRetryScheduler implements RetrySchedulerPort {

  private static final Logger log = LoggerFactory.getLogger(TaskSchedulerRetryScheduler.class);

  private final TaskScheduler taskScheduler;
  private final ConcurrentHashMap<String, ScheduledFuture<?>> tasks = new ConcurrentHashMap<>();

  public TaskSchedulerRetryScheduler(TaskScheduler taskScheduler) {
    this.taskScheduler = taskScheduler;
  }

  @Override
  public void schedule(String paymentReference, int attemptNumber, Instant runAt, Runnable task) {
    Objects.requireNonNull(paymentReference, "paymentReference must not be null");
    Objects.requireNonNull(runAt, "runAt must not be null");
    Objects.requireNonNull(task, "task must not be null");

    synchronized (tasks) {
      cancel(paymentReference);
      ScheduledFuture<?>[] holder = new ScheduledFuture<?>[1];
      ScheduledFuture<?> future =
          taskScheduler.schedule(
              () -> {
                try {
                  task.run();
                } catch (RuntimeException ex) {
                  log.error("Scheduled retry task failed for payment {}", paymentReference, ex);
                } finally {
                  ScheduledFuture<?> current = holder[0];
                  if (current != null) {
                    tasks.remove(paymentReference, current);
                  }
                }
              },
              runAt);
      holder[0] = future;
      if (future != null && !future.isDone()) {
        tasks.put(paymentReference, future);
      }
    }
  }

  @Override
  public void cancel(String paymentReference) {
    if (paymentReference == null) {
      return;
    }
    ScheduledFuture<?> future = tasks.remove(paymentReference);
    if (future != null) {
      future.cancel(false);
    }
  }

  @Override
  public boolean hasScheduledTask(String paymentReference) {
    if (paymentReference == null) {
      return false;
    }
    ScheduledFuture<?> future = tasks.get(paymentReference);
    return future != null && !future.isDone() && !future.isCancelled();
  }
}
