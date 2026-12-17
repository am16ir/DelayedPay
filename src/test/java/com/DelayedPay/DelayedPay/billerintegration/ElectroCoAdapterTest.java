package com.DelayedPay.DelayedPay.billerintegration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.billerintegration.adapters.ElectroCoAdapter;
import com.DelayedPay.DelayedPay.billerintegration.config.BillerClientProperties;
import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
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

class ElectroCoAdapterTest {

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

    adapter = new ElectroCoAdapter(restClient, properties);
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
    executor.shutdownNow();
  }

  @Test
  void inquire_whenUnpaid_returnsPayableBill() {
    server.createContext(
        "/api/v1/bills/1001",
        exchange ->
            sendJson(
                exchange,
                200,
                """
                {"meterNumber":"1001","amount":150.50,"status":"UNPAID"}
                """));

    BillInquiryResult result = adapter.inquire("1001");

    assertThat(result.billerCode()).isEqualTo("ELECTROCO");
    assertThat(result.dueAmount()).isEqualByComparingTo("150.50");
    assertThat(result.isPayable()).isTrue();
  }

  @Test
  void inquire_whenPaid_returnsNotPayableBill() {
    server.createContext(
        "/api/v1/bills/1002",
        exchange ->
            sendJson(
                exchange,
                200,
                """
                {"meterNumber":"1002","amount":0.00,"status":"PAID"}
                """));

    BillInquiryResult result = adapter.inquire("1002");

    assertThat(result.isPayable()).isFalse();
  }

  @Test
  void inquire_whenNotFound_throwsBillNotFoundException() {
    server.createContext(
        "/api/v1/bills/9999", exchange -> sendJson(exchange, 404, "{\"errorCode\":\"NOT_FOUND\"}"));

    assertThatThrownBy(() -> adapter.inquire("9999")).isInstanceOf(BillNotFoundException.class);
  }

  @Test
  void submit_whenPaid_returnsCompleted() {
    server.createContext(
        "/api/v1/payments",
        exchange ->
            sendJson(
                exchange,
                200,
                """
                {"status":"PAID","billerTransactionId":"ELC-TX-1","reference":"PAY-ELC-1","meterNumber":"1001","paidAmount":150.50}
                """));

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-ELC-1", "ELECTROCO", "1001", new BigDecimal("150.50"), null));

    assertThat(response.status()).isEqualTo("COMPLETED");
    assertThat(response.billerReference()).isEqualTo("ELC-TX-1");
    assertThat(response.errorCode()).isNull();
  }

  @Test
  void submit_whenRejected_returnsFailedWithErrorCode() {
    server.createContext(
        "/api/v1/payments",
        exchange ->
            sendJson(
                exchange,
                422,
                """
                {"status":"REJECTED","errorCode":"BILL_REJECTED","reference":"PAY-ELC-2","message":"Bill already paid"}
                """));

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-ELC-2", "ELECTROCO", "REJECT-1001", new BigDecimal("150.50"), null));

    assertThat(response.status()).isEqualTo("FAILED");
    assertThat(response.errorCode()).isEqualTo("BILL_REJECTED");
    assertThat(response.errorMessage()).isEqualTo("Bill already paid");
  }

  @Test
  void submit_whenTimeout_returnsUnknown() {
    server.createContext(
        "/api/v1/payments",
        exchange -> {
          try {
            Thread.sleep(1000);
            sendJson(exchange, 200, "{\"status\":\"PAID\"}");
          } catch (InterruptedException | IOException ignored) {
            Thread.currentThread().interrupt();
          }
        });

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-ELC-3", "ELECTROCO", "SLOW-1001", new BigDecimal("150.50"), null));

    assertThat(response.status()).isEqualTo("UNKNOWN");
    assertThat(response.errorCode()).isEqualTo("BILLER_TIMEOUT");
  }

  @Test
  void checkStatus_whenPaid_returnsCompleted() {
    AtomicReference<String> method = new AtomicReference<>();
    AtomicReference<String> path = new AtomicReference<>();
    server.createContext(
        "/api/v1/payments/PAY-ELC-10",
        exchange -> {
          method.set(exchange.getRequestMethod());
          path.set(exchange.getRequestURI().getPath());
          sendJson(
              exchange,
              200,
              """
              {"status":"PAID","billerTransactionId":"ELC-ST-10","reference":"PAY-ELC-10"}
              """);
        });

    BillerPaymentResponse response = adapter.checkStatus("PAY-ELC-10");

    assertThat(method.get()).isEqualTo("GET");
    assertThat(path.get()).isEqualTo("/api/v1/payments/PAY-ELC-10");
    assertThat(response.status()).isEqualTo("COMPLETED");
    assertThat(response.billerReference()).isEqualTo("ELC-ST-10");
  }

  @Test
  void checkStatus_whenFailedOrRejected_returnsFailed() {
    server.createContext(
        "/api/v1/payments/FAIL-1", exchange -> sendJson(exchange, 200, "{\"status\":\"FAILED\"}"));
    server.createContext(
        "/api/v1/payments/FAIL-2",
        exchange -> sendJson(exchange, 200, "{\"status\":\"REJECTED\"}"));

    assertThat(adapter.checkStatus("FAIL-1").status()).isEqualTo("FAILED");
    assertThat(adapter.checkStatus("FAIL-1").errorCode()).isEqualTo("BILL_REJECTED");
    assertThat(adapter.checkStatus("FAIL-2").status()).isEqualTo("FAILED");
  }

  @Test
  void checkStatus_whenPendingOrEmpty_returnsUnknown() {
    server.createContext(
        "/api/v1/payments/PENDING-1",
        exchange -> sendJson(exchange, 200, "{\"status\":\"PENDING\"}"));
    server.createContext("/api/v1/payments/EMPTY-1", exchange -> sendJson(exchange, 200, "{}"));

    assertThat(adapter.checkStatus("PENDING-1").status()).isEqualTo("UNKNOWN");
    assertThat(adapter.checkStatus("PENDING-1").errorCode()).isEqualTo("STATUS_PENDING");
    assertThat(adapter.checkStatus("EMPTY-1").errorCode()).isEqualTo("EMPTY_STATUS");
  }

  @Test
  void checkStatus_whenNotFoundOrServerError_returnsUnknown() {
    server.createContext(
        "/api/v1/payments/MISSING-1",
        exchange -> sendJson(exchange, 404, "{\"error\":\"not found\"}"));
    server.createContext(
        "/api/v1/payments/ERR-1", exchange -> sendJson(exchange, 500, "{\"error\":\"boom\"}"));

    assertThat(adapter.checkStatus("MISSING-1").status()).isEqualTo("UNKNOWN");
    assertThat(adapter.checkStatus("MISSING-1").errorCode()).isEqualTo("STATUS_CHECK_FAILED");
    assertThat(adapter.checkStatus("ERR-1").errorCode()).isEqualTo("STATUS_CHECK_FAILED");
  }

  @Test
  void handleCallback_throwsUnsupportedOperationException() {
    assertThatThrownBy(() ->
            adapter.handleCallback(new BillerCallbackPayload("cb-1", "PAY-ELC-1", "PAID", null)))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  private void sendJson(HttpExchange exchange, int status, String body) throws IOException {
    exchange.getRequestBody().readAllBytes();
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
