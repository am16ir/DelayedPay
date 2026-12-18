package com.DelayedPay.DelayedPay.billerintegration;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.DelayedPay.DelayedPay.billerintegration.adapters.ElectroCoAdapter;
import com.DelayedPay.DelayedPay.billerintegration.config.BillerClientProperties;
import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class ElectroCoAdapterTest {

    private static final String SIGNING_SECRET = "test-electroco-v2-secret";
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-18T08:00:00Z");
    private static final String EXPECTED_TIMESTAMP = String.valueOf(FIXED_INSTANT.getEpochSecond());
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);

    private HttpServer server;
    private ExecutorService executor;
    private ElectroCoAdapter adapter;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.start();

        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        BillerClientProperties properties = mock(BillerClientProperties.class, RETURNS_DEEP_STUBS);
        when(properties.electroco().baseUrl()).thenReturn(baseUrl);

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(300));
        requestFactory.setReadTimeout(Duration.ofMillis(300));
        RestClient restClient = RestClient.builder().requestFactory(requestFactory).build();

        adapter = new ElectroCoAdapter(restClient, properties, SIGNING_SECRET, FIXED_CLOCK);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        executor.shutdownNow();
    }

    @Test
    void inquire_whenOpen_convertsPiastersToPoundsAndSignsGetRequest() {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> timestamp = new AtomicReference<>();
        AtomicReference<String> signature = new AtomicReference<>();

        server.createContext(
                "/api/v2/bills/1001",
                exchange -> {
                    method.set(exchange.getRequestMethod());
                    path.set(exchange.getRequestURI().getPath());
                    timestamp.set(exchange.getRequestHeaders().getFirst("X-ElectroCo-Timestamp"));
                    signature.set(exchange.getRequestHeaders().getFirst("X-ElectroCo-Signature"));
                    sendJson(
                            exchange,
                            200,
                            """
              {"meter_id":"1001","amount_piasters":15050,"bill_state":"OPEN"}
              """);
                });

        BillInquiryResult result = adapter.inquire("1001");

        assertThat(result.billerCode()).isEqualTo("ELECTROCO");
        assertThat(result.billRef()).isEqualTo("1001");
        assertThat(result.dueAmount()).isEqualTo(new BigDecimal("150.50"));
        assertThat(result.isPayable()).isTrue();
        assertThat(method.get()).isEqualTo("GET");
        assertThat(path.get()).isEqualTo("/api/v2/bills/1001");
        assertThat(timestamp.get()).isEqualTo(EXPECTED_TIMESTAMP);
        assertThat(signature.get())
                .isEqualTo(expectedSignature("GET", "/api/v2/bills/1001", EXPECTED_TIMESTAMP, ""));
    }

    @Test
    void inquire_whenSettled_returnsNotPayableBill() {
        server.createContext(
                "/api/v2/bills/1002",
                exchange
                -> sendJson(
                        exchange,
                        200,
                        """
                {"meter_id":"1002","amount_piasters":0,"bill_state":"SETTLED"}
                """));

        BillInquiryResult result = adapter.inquire("1002");

        assertThat(result.dueAmount()).isEqualTo(new BigDecimal("0.00"));
        assertThat(result.isPayable()).isFalse();
    }

    @Test
    void inquire_whenNotFound_throwsBillNotFoundException() {
        server.createContext(
                "/api/v2/bills/9999",
                exchange -> sendJson(exchange, 404, "{\"code\":\"NOT_FOUND\"}"));

        assertThatThrownBy(() -> adapter.inquire("9999")).isInstanceOf(BillNotFoundException.class);
    }

    @Test
    void inquire_whenNegativePiasters_throwsIllegalStateException() {
        server.createContext(
                "/api/v2/bills/1003",
                exchange
                -> sendJson(
                        exchange,
                        200,
                        """
                {"meter_id":"1003","amount_piasters":-500,"bill_state":"OPEN"}
                """));

        assertThatThrownBy(() -> adapter.inquire("1003")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void submit_whenSettled_sendsV2FieldNamesPiastersAndValidSignature() {
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> timestamp = new AtomicReference<>();
        AtomicReference<String> signature = new AtomicReference<>();

        server.createContext(
                "/api/v2/payments",
                exchange -> {
                    requestBody.set(
                            new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    timestamp.set(exchange.getRequestHeaders().getFirst("X-ElectroCo-Timestamp"));
                    signature.set(exchange.getRequestHeaders().getFirst("X-ElectroCo-Signature"));
                    sendJsonBody(
                            exchange,
                            200,
                            """
              {"payment_state":"SETTLED","provider_tx_id":"ELC-V2-TX-1","client_ref":"PAY-ELC-1","meter_id":"1001","paid_piasters":15050}
              """);
                });

        BillerPaymentResponse response
                = adapter.submit(
                        new BillerPaymentRequest(
                                "PAY-ELC-1", "ELECTROCO", "1001", new BigDecimal("150.50"), null));

        assertThat(requestBody.get())
                .contains("\"meter_id\":\"1001\"")
                .contains("\"amount_piasters\":15050")
                .contains("\"client_ref\":\"PAY-ELC-1\"")
                .doesNotContain("meterNumber")
                .doesNotContain("\"amount\"")
                .doesNotContain("\"reference\"");
        assertThat(timestamp.get()).isEqualTo(EXPECTED_TIMESTAMP);
        assertThat(signature.get())
                .isEqualTo(
                        expectedSignature("POST", "/api/v2/payments", EXPECTED_TIMESTAMP, requestBody.get()));
        assertThat(response.status()).isEqualTo("COMPLETED");
        assertThat(response.billerReference()).isEqualTo("ELC-V2-TX-1");
        assertThat(response.errorCode()).isNull();
    }

    @Test
    void submit_whenSubPiasterAmount_throwsIllegalArgumentExceptionWithoutCallingBiller() {
        AtomicInteger calls = new AtomicInteger();
        server.createContext(
                "/api/v2/payments",
                exchange -> {
                    calls.incrementAndGet();
                    sendJson(exchange, 200, "{\"payment_state\":\"SETTLED\"}");
                });

        assertThatThrownBy(
                ()
                -> adapter.submit(
                        new BillerPaymentRequest(
                                "PAY-ELC-BAD", "ELECTROCO", "1001", new BigDecimal("150.505"), null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(calls.get()).isZero();
    }

    @Test
    void submit_whenDeclined_returnsFailedWithV2ErrorFields() {
        server.createContext(
                "/api/v2/payments",
                exchange
                -> sendJson(
                        exchange,
                        422,
                        """
                {"payment_state":"DECLINED","code":"BILL_REJECTED","client_ref":"PAY-ELC-2","detail":"Bill already paid"}
                """));

        BillerPaymentResponse response
                = adapter.submit(
                        new BillerPaymentRequest(
                                "PAY-ELC-2", "ELECTROCO", "REJECT-1001", new BigDecimal("150.50"), null));

        assertThat(response.status()).isEqualTo("FAILED");
        assertThat(response.errorCode()).isEqualTo("BILL_REJECTED");
        assertThat(response.errorMessage()).isEqualTo("Bill already paid");
    }

    @Test
    void submit_whenTimeout_returnsUnknown() {
        server.createContext(
                "/api/v2/payments",
                exchange -> {
                    try {
                        Thread.sleep(1000);
                        sendJson(exchange, 200, "{\"payment_state\":\"SETTLED\"}");
                    } catch (InterruptedException | IOException ignored) {
                        Thread.currentThread().interrupt();
                    }
                });

        BillerPaymentResponse response
                = adapter.submit(
                        new BillerPaymentRequest(
                                "PAY-ELC-3", "ELECTROCO", "SLOW-1001", new BigDecimal("150.50"), null));

        assertThat(response.status()).isEqualTo("UNKNOWN");
        assertThat(response.errorCode()).isEqualTo("BILLER_TIMEOUT");
    }

    @Test
    void submit_whenServerError_returnsUnknownCommunicationError() {
        server.createContext(
                "/api/v2/payments",
                exchange -> sendJson(exchange, 500, "{\"code\":\"INTERNAL_ERROR\"}"));

        BillerPaymentResponse response
                = adapter.submit(
                        new BillerPaymentRequest(
                                "PAY-ELC-500", "ELECTROCO", "1001", new BigDecimal("150.50"), null));

        assertThat(response.status()).isEqualTo("UNKNOWN");
        assertThat(response.errorCode()).isEqualTo("BILLER_COMMUNICATION_ERROR");
    }

    @Test
    void checkStatus_whenSettled_signsGetRequestAndReturnsCompleted() {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> timestamp = new AtomicReference<>();
        AtomicReference<String> signature = new AtomicReference<>();

        server.createContext(
                "/api/v2/payments/PAY-ELC-10",
                exchange -> {
                    method.set(exchange.getRequestMethod());
                    path.set(exchange.getRequestURI().getPath());
                    timestamp.set(exchange.getRequestHeaders().getFirst("X-ElectroCo-Timestamp"));
                    signature.set(exchange.getRequestHeaders().getFirst("X-ElectroCo-Signature"));
                    sendJson(
                            exchange,
                            200,
                            """
              {"payment_state":"SETTLED","provider_tx_id":"ELC-V2-ST-10","client_ref":"PAY-ELC-10"}
              """);
                });

        BillerPaymentResponse response = adapter.checkStatus("PAY-ELC-10");

        assertThat(method.get()).isEqualTo("GET");
        assertThat(path.get()).isEqualTo("/api/v2/payments/PAY-ELC-10");
        assertThat(timestamp.get()).isEqualTo(EXPECTED_TIMESTAMP);
        assertThat(signature.get())
                .isEqualTo(expectedSignature("GET", "/api/v2/payments/PAY-ELC-10", EXPECTED_TIMESTAMP, ""));
        assertThat(response.status()).isEqualTo("COMPLETED");
        assertThat(response.billerReference()).isEqualTo("ELC-V2-ST-10");
    }

    @Test
    void checkStatus_whenFailedOrDeclined_returnsFailed() {
        server.createContext(
                "/api/v2/payments/FAIL-1",
                exchange -> sendJson(exchange, 200, "{\"payment_state\":\"FAILED\"}"));
        server.createContext(
                "/api/v2/payments/FAIL-2",
                exchange -> sendJson(exchange, 200, "{\"payment_state\":\"DECLINED\"}"));

        assertThat(adapter.checkStatus("FAIL-1").status()).isEqualTo("FAILED");
        assertThat(adapter.checkStatus("FAIL-1").errorCode()).isEqualTo("BILL_REJECTED");
        assertThat(adapter.checkStatus("FAIL-2").status()).isEqualTo("FAILED");
    }

    @Test
    void checkStatus_whenPendingOrEmpty_returnsUnknown() {
        server.createContext(
                "/api/v2/payments/PENDING-1",
                exchange -> sendJson(exchange, 200, "{\"payment_state\":\"PENDING\"}"));
        server.createContext("/api/v2/payments/EMPTY-1", exchange -> sendJson(exchange, 200, "{}"));

        assertThat(adapter.checkStatus("PENDING-1").status()).isEqualTo("UNKNOWN");
        assertThat(adapter.checkStatus("PENDING-1").errorCode()).isEqualTo("STATUS_PENDING");
        assertThat(adapter.checkStatus("EMPTY-1").errorCode()).isEqualTo("EMPTY_STATUS");
    }

    @Test
    void checkStatus_whenNotFoundOrServerError_returnsUnknown() {
        server.createContext(
                "/api/v2/payments/MISSING-1",
                exchange -> sendJson(exchange, 404, "{\"code\":\"NOT_FOUND\"}"));
        server.createContext(
                "/api/v2/payments/ERR-1",
                exchange -> sendJson(exchange, 500, "{\"code\":\"INTERNAL_ERROR\"}"));

        assertThat(adapter.checkStatus("MISSING-1").status()).isEqualTo("UNKNOWN");
        assertThat(adapter.checkStatus("MISSING-1").errorCode()).isEqualTo("STATUS_CHECK_FAILED");
        assertThat(adapter.checkStatus("ERR-1").errorCode()).isEqualTo("STATUS_CHECK_FAILED");
    }

    @Test
    void handleCallback_throwsUnsupportedOperationException() {
        assertThatThrownBy(
                ()
                -> adapter.handleCallback(
                        new BillerCallbackPayload("cb-1", "PAY-ELC-1", "SETTLED", null)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    private String expectedSignature(String method, String path, String timestamp, String body) {
        try {
            String canonical = method + "\n" + path + "\n" + timestamp + "\n" + body;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SIGNING_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute expected HMAC signature", e);
        }
    }

    private void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        exchange.getRequestBody().readAllBytes();
        sendJsonBody(exchange, status, body);
    }

    private void sendJsonBody(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
