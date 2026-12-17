package com.DelayedPay.DelayedPay.payment.retry.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class BillerCallTimeoutGuardTest {

    @Test
    void execute_returnsResponseWhenBillerCompletesWithinTimeout() {
        BillerCallTimeoutGuard guard = new BillerCallTimeoutGuard(Duration.ofSeconds(1), 2);
        try {
            BillerPaymentResponse expected = new BillerPaymentResponse("COMPLETED", "BR-9", null, null);
            assertEquals(expected, guard.execute("AQUACO", () -> expected));
        } finally {
            guard.destroy();
        }
    }

    @Test
    void execute_returnsTimeoutResponseWhenBillerHangs() {
        BillerCallTimeoutGuard guard = new BillerCallTimeoutGuard(Duration.ofMillis(80), 2);
        CountDownLatch release = new CountDownLatch(1);
        try {
            BillerPaymentResponse response =
                    guard.execute(
                            "ELECTROCO",
                            () -> {
                                awaitQuietly(release);
                                return new BillerPaymentResponse("COMPLETED", "BR-LATE", null, null);
                            });

            assertEquals("UNKNOWN", response.status());
            assertEquals(BillerCallTimeoutGuard.BILLER_TIMEOUT_ERROR_CODE, response.errorCode());
        } finally {
            release.countDown();
            guard.destroy();
        }
    }

    @Test
    void execute_isolatesHungBillerFromOtherBillersAndBoundsConcurrencyPerBiller() throws Exception {
        BillerCallTimeoutGuard guard = new BillerCallTimeoutGuard(Duration.ofSeconds(2), 1);
        CountDownLatch electroStarted = new CountDownLatch(1);
        CountDownLatch electroRelease = new CountDownLatch(1);
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            Future<BillerPaymentResponse> stuckCall =
                    caller.submit(
                            () ->
                                    guard.execute(
                                            "ELECTROCO",
                                            () -> {
                                                electroStarted.countDown();
                                                awaitQuietly(electroRelease);
                                                return new BillerPaymentResponse("COMPLETED", "EL-1", null, null);
                                            }));

            assertTrue(electroStarted.await(1, TimeUnit.SECONDS));

            BillerPaymentResponse aquaResponse =
                    guard.execute(
                            "AQUACO", () -> new BillerPaymentResponse("COMPLETED", "AQ-1", null, null));
            assertEquals("COMPLETED", aquaResponse.status());
            assertEquals("AQ-1", aquaResponse.billerReference());

            BillerPaymentResponse busyElectro =
                    guard.execute(
                            "ELECTROCO", () -> new BillerPaymentResponse("COMPLETED", "EL-2", null, null));
            assertEquals(BillerCallTimeoutGuard.BILLER_BUSY_ERROR_CODE, busyElectro.errorCode());

            electroRelease.countDown();
            assertEquals("COMPLETED", stuckCall.get(1, TimeUnit.SECONDS).status());
        } finally {
            electroRelease.countDown();
            caller.shutdownNow();
            guard.destroy();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}