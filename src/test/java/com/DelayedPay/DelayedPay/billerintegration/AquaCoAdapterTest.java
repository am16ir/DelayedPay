package com.DelayedPay.DelayedPay.billerintegration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.DelayedPay.DelayedPay.billerintegration.adapters.AquaCoAdapter;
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

class AquaCoAdapterTest {

  private HttpServer server;
  private ExecutorService executor;
  private AquaCoAdapter adapter;

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    executor = Executors.newCachedThreadPool();
    server.setExecutor(executor);
    server.start();

    String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    BillerClientProperties properties = mock(BillerClientProperties.class, RETURNS_DEEP_STUBS);
    when(properties.aquaco().baseUrl()).thenReturn(baseUrl);

    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofMillis(300));
    requestFactory.setReadTimeout(Duration.ofMillis(300));
    RestClient restClient = RestClient.builder().requestFactory(requestFactory).build();

    adapter = new AquaCoAdapter(restClient, properties);
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
    executor.shutdownNow();
  }

  @Test
  void inquire_whenOpen_returnsPayableBill() {
    server.createContext(
        "/ws/aquaco",
        exchange ->
            sendXml(
                exchange,
                200,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
                  <soap:Body>
                    <GetWaterBillResponse>
                      <AccountCode>WTR-1001</AccountCode>
                      <DueValue>85.25</DueValue>
                      <BillStatus>OPEN</BillStatus>
                    </GetWaterBillResponse>
                  </soap:Body>
                </soap:Envelope>
                """));

    BillInquiryResult result = adapter.inquire("WTR-1001");

    assertThat(result.billerCode()).isEqualTo("AQUACO");
    assertThat(result.dueAmount()).isEqualByComparingTo("85.25");
    assertThat(result.isPayable()).isTrue();
  }

  @Test
  void inquire_whenNotFound_throwsBillNotFoundException() {
    server.createContext("/ws/aquaco", exchange -> sendXml(exchange, 404, "<fault/>"));

    assertThatThrownBy(() -> adapter.inquire("WTR-9999")).isInstanceOf(BillNotFoundException.class);
  }

  @Test
  void submit_whenSettled_returnsCompleted() {
    server.createContext(
        "/ws/aquaco",
        exchange ->
            sendXml(
                exchange,
                200,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
                  <soap:Body>
                    <PayWaterBillResponse>
                      <PaymentStatus>SETTLED</PaymentStatus>
                      <WaterReceiptNo>AQUA-RCPT-1</WaterReceiptNo>
                    </PayWaterBillResponse>
                  </soap:Body>
                </soap:Envelope>
                """));

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-AQUA-1", "AQUACO", "WTR-1001", new BigDecimal("85.25"), null));

    assertThat(response.status()).isEqualTo("COMPLETED");
    assertThat(response.billerReference()).isEqualTo("AQUA-RCPT-1");
  }

  @Test
  void submit_hardCase3_whenSoapFault_returnsFailedWithErrorCode() {
    server.createContext(
        "/ws/aquaco",
        exchange ->
            sendXml(
                exchange,
                400,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
                  <soap:Body>
                    <soap:Fault>
                      <faultstring>Overpayment not allowed</faultstring>
                      <detail><ErrorCode>OVERPAYMENT_NOT_ALLOWED</ErrorCode></detail>
                    </soap:Fault>
                  </soap:Body>
                </soap:Envelope>
                """));

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-AQUA-2", "AQUACO", "OVERPAY-1001", new BigDecimal("5000.00"), null));

    assertThat(response.status()).isEqualTo("FAILED");
    assertThat(response.errorCode()).isEqualTo("OVERPAYMENT_NOT_ALLOWED");
    assertThat(response.errorMessage()).isEqualTo("Overpayment not allowed");
  }

  @Test
  void submit_whenTimeout_returnsUnknown() {
    server.createContext(
        "/ws/aquaco",
        exchange -> {
          try {
            Thread.sleep(1000);
            sendXml(exchange, 200, "<ok/>");
          } catch (InterruptedException | IOException ignored) {
            Thread.currentThread().interrupt();
          }
        });

    BillerPaymentResponse response =
        adapter.submit(
            new BillerPaymentRequest(
                "PAY-AQUA-3", "AQUACO", "SLOW-1001", new BigDecimal("85.25"), null));

    assertThat(response.status()).isEqualTo("UNKNOWN");
    assertThat(response.errorCode()).isEqualTo("BILLER_TIMEOUT");
  }

  @Test
  void checkStatus_whenSettled_sendsStatusRequestAndReturnsCompleted() {
    AtomicReference<String> requestBody = new AtomicReference<>();
    server.createContext(
        "/ws/aquaco",
        exchange -> {
          requestBody.set(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          sendXmlBody(
              exchange,
              200,
              """
              <?xml version="1.0" encoding="UTF-8"?>
              <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
                <soap:Body>
                  <GetWaterPaymentStatusResponse>
                    <PaymentStatus>SETTLED</PaymentStatus>
                    <WaterReceiptNo>AQUA-ST-1</WaterReceiptNo>
                  </GetWaterPaymentStatusResponse>
                </soap:Body>
              </soap:Envelope>
              """);
        });

    BillerPaymentResponse response = adapter.checkStatus("PAY-AQUA-10");

    assertThat(requestBody.get())
        .contains("<GetWaterPaymentStatusRequest>")
        .contains("<ClientCorrelationId>PAY-AQUA-10</ClientCorrelationId>");
    assertThat(response.status()).isEqualTo("COMPLETED");
    assertThat(response.billerReference()).isEqualTo("AQUA-ST-1");
  }

  @Test
  void checkStatus_whenFailed_returnsFailed() {
    server.createContext(
        "/ws/aquaco",
        exchange ->
            sendXml(
                exchange,
                200,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
                  <soap:Body>
                    <GetWaterPaymentStatusResponse>
                      <PaymentStatus>FAILED</PaymentStatus>
                      <WaterReceiptNo></WaterReceiptNo>
                    </GetWaterPaymentStatusResponse>
                  </soap:Body>
                </soap:Envelope>
                """));

    BillerPaymentResponse response = adapter.checkStatus("FAIL-AQUA-1");

    assertThat(response.status()).isEqualTo("FAILED");
    assertThat(response.errorCode()).isEqualTo("SOAP_PAYMENT_FAILED");
  }

  @Test
  void checkStatus_whenPending_returnsUnknown() {
    server.createContext(
        "/ws/aquaco",
        exchange ->
            sendXml(
                exchange,
                200,
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
                  <soap:Body>
                    <GetWaterPaymentStatusResponse>
                      <PaymentStatus>PENDING</PaymentStatus>
                    </GetWaterPaymentStatusResponse>
                  </soap:Body>
                </soap:Envelope>
                """));

    BillerPaymentResponse response = adapter.checkStatus("PENDING-AQUA-1");

    assertThat(response.status()).isEqualTo("UNKNOWN");
    assertThat(response.errorCode()).isEqualTo("STATUS_PENDING");
  }

  @Test
  void checkStatus_whenServerErrorOrInvalidXml_returnsUnknown() {
    server.createContext("/ws/aquaco", exchange -> sendXml(exchange, 500, "not-xml"));

    BillerPaymentResponse response = adapter.checkStatus("ERR-AQUA-1");

    assertThat(response.status()).isEqualTo("UNKNOWN");
    assertThat(response.errorCode()).isEqualTo("STATUS_CHECK_FAILED");
  }

  @Test
  void handleCallback_throwsUnsupportedOperationException() {
    assertThatThrownBy(() ->
            adapter.handleCallback(
                new BillerCallbackPayload("cb-1", "PAY-AQUA-1", "SETTLED", null)))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  private void sendXml(HttpExchange exchange, int status, String body) throws IOException {
    exchange.getRequestBody().readAllBytes();
    sendXmlBody(exchange, status, body);
  }

  private void sendXmlBody(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=UTF-8");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
