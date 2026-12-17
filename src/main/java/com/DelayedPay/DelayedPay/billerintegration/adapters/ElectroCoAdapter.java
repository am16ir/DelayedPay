package com.DelayedPay.DelayedPay.billerintegration.adapters;

import com.DelayedPay.DelayedPay.billerintegration.BillNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.config.BillerClientProperties;
import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component("ELECTROCO")
public class ElectroCoAdapter implements BillerAdapter {

  private static final String BILLER_CODE = "ELECTROCO";

  private final RestClient restClient;
  private final String baseUrl;

  public ElectroCoAdapter(RestClient billerRestClient, BillerClientProperties properties) {
    this.restClient = billerRestClient;
    this.baseUrl = properties.electroco().baseUrl();
  }

  @Override
  public BillInquiryResult inquire(String billRef) {
    try {
      ElectroCoInquiryResponse response =
          restClient
              .get()
              .uri(baseUrl + "/api/v1/bills/{meterNumber}", billRef)
              .accept(MediaType.APPLICATION_JSON)
              .retrieve()
              .body(ElectroCoInquiryResponse.class);

      if (response == null) {
        throw new IllegalStateException("Empty inquiry response from ElectroCo");
      }

      boolean isPayable = "UNPAID".equalsIgnoreCase(response.status());
      return new BillInquiryResult(
          BILLER_CODE, response.meterNumber(), response.amount(), null, isPayable);

    } catch (HttpClientErrorException e) {
      if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
        throw new BillNotFoundException(
            BILLER_CODE, billRef, "Electricity meter not found: " + billRef);
      }
      throw e;
    }
  }

  @Override
  public BillerPaymentResponse submit(BillerPaymentRequest request) {
    ElectroCoPaymentRequest payload =
        new ElectroCoPaymentRequest(
            request.billRef(), request.amount(), request.paymentReference());

    try {
      ElectroCoPaymentResponse response =
          restClient
              .post()
              .uri(baseUrl + "/api/v1/payments")
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .body(payload)
              .retrieve()
              .body(ElectroCoPaymentResponse.class);

      if (response != null && "PAID".equalsIgnoreCase(response.status())) {
        return new BillerPaymentResponse("COMPLETED", response.billerTransactionId(), null, null);
      }

      return new BillerPaymentResponse(
          "UNKNOWN", null, "UNEXPECTED_RESPONSE", "Unexpected payment response from ElectroCo");

    } catch (HttpClientErrorException e) {
      ElectroCoErrorResponse errorBody = parseErrorBody(e);
      String errorCode =
          errorBody != null && errorBody.errorCode() != null
              ? errorBody.errorCode()
              : "HTTP_" + e.getStatusCode().value();
      String errorMessage =
          errorBody != null && errorBody.message() != null
              ? errorBody.message()
              : "ElectroCo rejected payment";
      return new BillerPaymentResponse("FAILED", null, errorCode, errorMessage);

    } catch (ResourceAccessException e) {
      return new BillerPaymentResponse(
          "UNKNOWN", null, "BILLER_TIMEOUT", "ElectroCo did not respond within timeout");
    } catch (RestClientException e) {
      if (isTimeout(e)) {
        return new BillerPaymentResponse(
            "UNKNOWN", null, "BILLER_TIMEOUT", "ElectroCo did not respond within timeout");
      }
      return new BillerPaymentResponse(
          "UNKNOWN", null, "BILLER_COMMUNICATION_ERROR", "ElectroCo communication error");
    }
  }

  @Override
  public BillerPaymentResponse checkStatus(String paymentReference) {
    try {
      ElectroCoPaymentResponse response =
          restClient
              .get()
              .uri(baseUrl + "/api/v1/payments/{reference}", paymentReference)
              .accept(MediaType.APPLICATION_JSON)
              .retrieve()
              .body(ElectroCoPaymentResponse.class);

      if (response == null || response.status() == null) {
        return new BillerPaymentResponse(
            "UNKNOWN", null, "EMPTY_STATUS", "Empty status from ElectroCo");
      }
      if ("PAID".equalsIgnoreCase(response.status())) {
        return new BillerPaymentResponse("COMPLETED", response.billerTransactionId(), null, null);
      }
      if ("FAILED".equalsIgnoreCase(response.status())
          || "REJECTED".equalsIgnoreCase(response.status())) {
        return new BillerPaymentResponse(
            "FAILED", null, "BILL_REJECTED", "ElectroCo payment failed");
      }
      return new BillerPaymentResponse(
          "UNKNOWN", null, "STATUS_PENDING", "Status: " + response.status());
    } catch (RestClientException e) {
      return new BillerPaymentResponse(
          "UNKNOWN", null, "STATUS_CHECK_FAILED", "Could not verify ElectroCo status");
    }
  }

  @Override
  public BillerPaymentResponse handleCallback(BillerCallbackPayload callback) {
    throw new UnsupportedOperationException("ElectroCo is synchronous and does not use callbacks");
  }

  private ElectroCoErrorResponse parseErrorBody(HttpClientErrorException e) {
    try {
      return e.getResponseBodyAs(ElectroCoErrorResponse.class);
    } catch (Exception ignored) {
      return null;
    }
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

  private record ElectroCoInquiryResponse(String meterNumber, BigDecimal amount, String status) {}

  private record ElectroCoPaymentRequest(String meterNumber, BigDecimal amount, String reference) {}

  private record ElectroCoPaymentResponse(
      String status,
      String billerTransactionId,
      String reference,
      String meterNumber,
      BigDecimal paidAmount) {}

  private record ElectroCoErrorResponse(
      String status, String errorCode, String reference, String message) {}
}
