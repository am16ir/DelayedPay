package com.DelayedPay.DelayedPay.billerintegration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.billerintegration.adapters.TopUpNetAdapter;
import com.DelayedPay.DelayedPay.billerintegration.config.BillerClientProperties;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

class TopUpNetAdapterTest {

  private static final String CALLBACK_URL = "http://localhost:8080/api/v1/callbacks/topupnet";

  private HttpServer server;
  private ExecutorService executor;
  private TopUpNetAdapter adapter;

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    executor = Executors.newCachedThreadPool();
    server.setExecutor(executor);
    server.start();

    String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    BillerClientProperties properties = mock(BillerClientProperties.class, RETURNS_DEEP_STUBS);
    when(properties.topupnet().baseUrl()).thenReturn(baseUrl);
    when(properties.topupnet().callbackUrl()).thenReturn(CALLBACK_URL);

    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofMillis(300));
    requestFactory.setReadTimeout(Duration.ofMillis(300));
    RestClient restClient = RestClient.builder().requestFactory(requestFactory).build();

    adapter = new TopUpNetAdapter(restClient, properties);
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
    executor.shutdownNow();
  }

  @Test
  void inquire_throwsUnsupportedOperationException() {
    assertThatThrownBy(() -> adapter.inquire("01012345678"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void submit_whenAccepted_returnsSentToBillerAndUsesCustomerPhone() {
    AtomicReference<String> requestBody = new AtomicReference<>();
    server.createContext(
        "/api/v1/topups",
        exchange -> {
          requestBody.set(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          sendJsonBody(exchange, 202, "{\"status\":\"accepted\",\"reference\":\"PAY-TOP-1\"}");
        });

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-TOP-1", "TOPUPNET", "FALLBACK-REF", new BigDecimal("50.00"), "01012345678"));

    assertThat(requestBody.get()).contains("01012345678").contains(CALLBACK_URL);
    assertThat(response.status()).isEqualTo("SENT_TO_BILLER");
  }

  @Test
  void submit_whenCustomerPhoneBlank_fallsBackToBillRef() {
    AtomicReference<String> requestBody = new AtomicReference<>();
    server.createContext(
        "/api/v1/topups",
        exchange -> {
          requestBody.set(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          sendJsonBody(exchange, 202, "{\"status\":\"accepted\",\"reference\":\"PAY-TOP-2\"}");
        });

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-TOP-2", "TOPUPNET", "01099999999", new BigDecimal("50.00"), "   "));

    assertThat(requestBody.get()).contains("01099999999");
    assertThat(response.status()).isEqualTo("SENT_TO_BILLER");
  }

  @Test
  void submit_whenClientError_returnsFailed() {
    server.createContext("/api/v1/topups", exchange -> sendJson(exchange, 400, "{}"));

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-TOP-3", "TOPUPNET", "01012345678", new BigDecimal("50.00"), null));

    assertThat(response.status()).isEqualTo("FAILED");
    assertThat(response.errorCode()).isEqualTo("HTTP_400");
  }

  @Test
  void submit_whenTimeout_returnsUnknown() {
    server.createContext(
        "/api/v1/topups",
        exchange -> {
          try {
            Thread.sleep(1000);
            sendJson(exchange, 202, "{\"status\":\"accepted\"}");
          } catch (InterruptedException | IOException ignored) {
            Thread.currentThread().interrupt();
          }
        });

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-TOP-4", "TOPUPNET", "01012345678", new BigDecimal("50.00"), null));

    assertThat(response.status()).isEqualTo("UNKNOWN");
    assertThat(response.errorCode()).isEqualTo("BILLER_TIMEOUT");
  }

  @Test
  void checkStatus_whenSuccess_returnsCompleted() {
    server.createContext(
        "/api/v1/topups/PAY-TOP-10",
        exchange ->
            sendJson(exchange, 200, "{\"status\":\"success\",\"providerTxId\":\"TOP-ST-10\"}"));

    BillerPaymentResponse response = adapter.checkStatus("PAY-TOP-10");

    assertThat(response.status()).isEqualTo("COMPLETED");
    assertThat(response.billerReference()).isEqualTo("TOP-ST-10");
  }

  @Test
  void checkStatus_whenFailed_returnsFailedWithReasonOrDefault() {
    server.createContext(
        "/api/v1/topups/FAIL-1",
        exchange ->
            sendJson(
                exchange,
                200,
                "{\"status\":\"failed\",\"providerTxId\":\"TOP-F1\",\"reason\":\"Subscriber barred\"}"));
    server.createContext(
        "/api/v1/topups/FAIL-2",
        exchange -> sendJson(exchange, 200, "{\"status\":\"failed\",\"providerTxId\":\"TOP-F2\"}"));

    BillerPaymentResponse withReason = adapter.checkStatus("FAIL-1");
    BillerPaymentResponse defaultReason = adapter.checkStatus("FAIL-2");

    assertThat(withReason.status()).isEqualTo("FAILED");
    assertThat(withReason.errorCode()).isEqualTo("TOPUP_FAILED");
    assertThat(withReason.errorMessage()).isEqualTo("Subscriber barred");
    assertThat(defaultReason.errorMessage()).isEqualTo("TopUpNet top-up failed");
  }

  @Test
  void checkStatus_whenPendingOrAccepted_returnsSentToBiller() {
    server.createContext(
        "/api/v1/topups/PENDING-1",
        exchange -> sendJson(exchange, 200, "{\"status\":\"pending\"}"));
    server.createContext(
        "/api/v1/topups/PENDING-2",
        exchange -> sendJson(exchange, 200, "{\"status\":\"accepted\"}"));

    assertThat(adapter.checkStatus("PENDING-1").status()).isEqualTo("SENT_TO_BILLER");
    assertThat(adapter.checkStatus("PENDING-1").errorCode()).isEqualTo("AWAITING_CALLBACK");
    assertThat(adapter.checkStatus("PENDING-2").status()).isEqualTo("SENT_TO_BILLER");
  }

  @Test
  void checkStatus_whenEmptyOrUnknownOrHttpError_returnsUnknown() {
    server.createContext("/api/v1/topups/EMPTY-1", exchange -> sendJson(exchange, 200, "{}"));
    server.createContext(
        "/api/v1/topups/OTHER-1",
        exchange -> sendJson(exchange, 200, "{\"status\":\"processing\"}"));
    server.createContext("/api/v1/topups/ERR-1", exchange -> sendJson(exchange, 404, "{}"));

    assertThat(adapter.checkStatus("EMPTY-1").errorCode()).isEqualTo("EMPTY_STATUS");
    assertThat(adapter.checkStatus("OTHER-1").errorCode()).isEqualTo("STATUS_PENDING");
    assertThat(adapter.checkStatus("ERR-1").errorCode()).isEqualTo("STATUS_CHECK_FAILED");
  }

  @Test
  void handleCallback_mapsSuccessFailedAndInvalidStatuses() {
    BillerPaymentResponse ok =
        adapter.handleCallback(new BillerCallbackPayload("cb-1", "PAY-TOP-1", "success", null));
    BillerPaymentResponse failed =
        adapter.handleCallback(
            new BillerCallbackPayload("cb-2", "PAY-TOP-2", "failed", "No credit"));
    BillerPaymentResponse failedDefault =
        adapter.handleCallback(new BillerCallbackPayload("cb-3", "PAY-TOP-3", "failed", "  "));
    BillerPaymentResponse invalid =
        adapter.handleCallback(new BillerCallbackPayload("cb-4", "PAY-TOP-4", "weird", null));

    assertThat(ok.status()).isEqualTo("COMPLETED");
    assertThat(ok.billerReference()).isEqualTo("cb-1");
    assertThat(failed.status()).isEqualTo("FAILED");
    assertThat(failed.errorCode()).isEqualTo("TOPUP_FAILED");
    assertThat(failed.errorMessage()).isEqualTo("No credit");
    assertThat(failedDefault.errorMessage()).isEqualTo("TopUpNet reported top-up failure");
    assertThat(invalid.status()).isEqualTo("UNKNOWN");
    assertThat(invalid.errorCode()).isEqualTo("INVALID_CALLBACK_STATUS");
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
