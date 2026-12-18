package com.DelayedPay.DelayedPay.payment.retry.service;

import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.springframework.beans.factory.DisposableBean;

public class BillerCallTimeoutGuard implements DisposableBean {

  public static final String BILLER_TIMEOUT_ERROR_CODE = "BILLER_TIMEOUT";
  public static final String BILLER_BUSY_ERROR_CODE = "BILLER_CONCURRENCY_LIMIT";

  private final Duration timeout;
  private final int maxConcurrencyPerBiller;
  private final ConcurrentHashMap<String, BillerLane> lanes = new ConcurrentHashMap<>();

  public BillerCallTimeoutGuard(Duration timeout, int maxConcurrencyPerBiller) {
    Objects.requireNonNull(timeout, "timeout must not be null");
    if (timeout.isZero() || timeout.isNegative()) {
      throw new IllegalArgumentException("timeout must be positive");
    }
    if (maxConcurrencyPerBiller < 1) {
      throw new IllegalArgumentException("maxConcurrencyPerBiller must be at least 1");
    }
    this.timeout = timeout;
    this.maxConcurrencyPerBiller = maxConcurrencyPerBiller;
  }

  public BillerPaymentResponse execute(String billerCode, Supplier<BillerPaymentResponse> call) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("billerCode must not be blank");
    }
    Objects.requireNonNull(call, "call must not be null");

    String key = billerCode.trim().toUpperCase(Locale.ROOT);
    BillerLane lane = lanes.computeIfAbsent(key, this::createLane);
    if (!lane.semaphore().tryAcquire()) {
      return new BillerPaymentResponse(
          "UNKNOWN", null, BILLER_BUSY_ERROR_CODE, "Concurrency limit reached for biller " + key);
    }

    Future<BillerPaymentResponse> future;
    try {
      future =
          lane.executor()
              .submit(() -> {
                try {
                  return call.get();
                } finally {
                  lane.semaphore().release();
                }
              });
    } catch (RuntimeException ex) {
      lane.semaphore().release();
      return new BillerPaymentResponse("UNKNOWN", null, "BILLER_ERROR", ex.getMessage());
    }

    try {
      return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException ex) {
      future.cancel(true);
      return new BillerPaymentResponse(
          "UNKNOWN",
          null,
          BILLER_TIMEOUT_ERROR_CODE,
          "Biller call timed out after " + timeout.toMillis() + " ms");
    } catch (InterruptedException ex) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      return new BillerPaymentResponse(
          "UNKNOWN", null, BILLER_TIMEOUT_ERROR_CODE, "Interrupted while waiting for biller");
    } catch (ExecutionException ex) {
      Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
      return new BillerPaymentResponse("UNKNOWN", null, "BILLER_ERROR", cause.getMessage());
    }
  }

  @Override
  public void destroy() {
    lanes.values().forEach(lane -> lane.executor().shutdownNow());
  }

  private BillerLane createLane(String billerKey) {
    AtomicInteger threadSeq = new AtomicInteger(1);
    ExecutorService executor =
        Executors.newFixedThreadPool(
            maxConcurrencyPerBiller,
            runnable -> {
              Thread thread =
                  new Thread(
                      runnable, "biller-call-" + billerKey + "-" + threadSeq.getAndIncrement());
              thread.setDaemon(true);
              return thread;
            });
    return new BillerLane(new Semaphore(maxConcurrencyPerBiller), executor);
  }

  private record BillerLane(Semaphore semaphore, ExecutorService executor) {}
}
