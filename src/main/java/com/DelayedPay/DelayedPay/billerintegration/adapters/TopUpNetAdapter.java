package com.DelayedPay.DelayedPay.billerintegration.adapters;

import com.DelayedPay.DelayedPay.billerintegration.config.BillerClientProperties;
import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component("TOPUPNET")
public class TopUpNetAdapter implements BillerAdapter {

  private final RestClient restClient;
  private final String baseUrl;
  private final String callbackUrl;

  public TopUpNetAdapter(RestClient billerRestClient, BillerClientProperties properties) {
    this.restClient = billerRestClient;
    this.baseUrl = properties.topupnet().baseUrl();
    this.callbackUrl = properties.topupnet().callbackUrl();
  }

  @Override
  public BillInquiryResult inquire(String billRef) {
    throw new UnsupportedOperationException("TopUpNet mobile top-up does not support bill inquiry");
  }

  @Override
  public BillerPaymentResponse submit(BillerPaymentRequest request) {
    String phoneNumber =
        (request.customerPhone() != null && !request.customerPhone().isBlank())
            ? request.customerPhone()
            : request.billRef();

    TopUpNetRequest payload =
        new TopUpNetRequest(phoneNumber, request.amount(), request.paymentReference(), callbackUrl);

    try {
      TopUpNetAcceptedResponse response =
          restClient
              .post()
              .uri(baseUrl + "/api/v1/topups")
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .body(payload)
              .retrieve()
              .body(TopUpNetAcceptedResponse.class);

      if (response != null && "accepted".equalsIgnoreCase(response.status())) {
        return new BillerPaymentResponse("SENT_TO_BILLER", null, null, null);
      }

      return new BillerPaymentResponse(
          "UNKNOWN", null, "UNEXPECTED_RESPONSE", "Unexpected response from TopUpNet");

    } catch (HttpClientErrorException e) {
      return new BillerPaymentResponse(
          "FAILED", null, "HTTP_" + e.getStatusCode().value(), "TopUpNet rejected top-up request");
    } catch (ResourceAccessException e) {
      return new BillerPaymentResponse(
          "UNKNOWN", null, "BILLER_TIMEOUT", "TopUpNet did not respond within timeout");
    } catch (RestClientException e) {
      if (isTimeout(e)) {
        return new BillerPaymentResponse(
            "UNKNOWN", null, "BILLER_TIMEOUT", "TopUpNet did not respond within timeout");
      }
      return new BillerPaymentResponse(
          "UNKNOWN", null, "BILLER_COMMUNICATION_ERROR", "TopUpNet communication error");
    }
  }

  @Override
  public BillerPaymentResponse checkStatus(String paymentReference) {
    try {
      TopUpNetStatusResponse response =
          restClient
              .get()
              .uri(baseUrl + "/api/v1/topups/{reference}", paymentReference)
              .accept(MediaType.APPLICATION_JSON)
              .retrieve()
              .body(TopUpNetStatusResponse.class);

      if (response == null || response.status() == null) {
        return new BillerPaymentResponse(
            "UNKNOWN", null, "EMPTY_STATUS", "Empty status from TopUpNet");
      }
      if ("success".equalsIgnoreCase(response.status())) {
        return new BillerPaymentResponse("COMPLETED", response.providerTxId(), null, null);
      }
      if ("failed".equalsIgnoreCase(response.status())) {
        String reason =
            (response.reason() != null && !response.reason().isBlank())
                ? response.reason()
                : "TopUpNet top-up failed";
        return new BillerPaymentResponse("FAILED", response.providerTxId(), "TOPUP_FAILED", reason);
      }
      if ("pending".equalsIgnoreCase(response.status())
          || "accepted".equalsIgnoreCase(response.status())) {
        return new BillerPaymentResponse(
            "SENT_TO_BILLER", null, "AWAITING_CALLBACK", "TopUpNet still pending");
      }
      return new BillerPaymentResponse(
          "UNKNOWN", null, "STATUS_PENDING", "Status: " + response.status());
    } catch (RestClientException e) {
      return new BillerPaymentResponse(
          "UNKNOWN", null, "STATUS_CHECK_FAILED", "Could not verify TopUpNet status");
    }
  }

  @Override
  public BillerPaymentResponse handleCallback(BillerCallbackPayload callback) {
    if ("success".equalsIgnoreCase(callback.status())) {
      return new BillerPaymentResponse("COMPLETED", callback.callbackId(), null, null);
    }

    if ("failed".equalsIgnoreCase(callback.status())) {
      String reason =
          (callback.reason() != null && !callback.reason().isBlank())
              ? callback.reason()
              : "TopUpNet reported top-up failure";
      return new BillerPaymentResponse("FAILED", callback.callbackId(), "TOPUP_FAILED", reason);
    }

    return new BillerPaymentResponse(
        "UNKNOWN",
        callback.callbackId(),
        "INVALID_CALLBACK_STATUS",
        "Unrecognized TopUpNet callback status: " + callback.status());
  }

  private boolean isTimeout(Throwable ex) {
    Throwable current = ex;
    while (current != null) {
      if (current instanceof SocketTimeoutException) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  private record TopUpNetRequest(
      String phoneNumber, BigDecimal amount, String reference, String callbackUrl) {}

  private record TopUpNetAcceptedResponse(String status, String reference) {}

  private record TopUpNetStatusResponse(String status, String providerTxId, String reason) {}
}
