package com.DelayedPay.DelayedPay.billerintegration.adapters;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import com.DelayedPay.DelayedPay.billerintegration.BillNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.config.BillerClientProperties;
import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;

@Component("ELECTROCO")
public class ElectroCoAdapter implements BillerAdapter {

    private static final String BILLER_CODE = "ELECTROCO";
    private static final String HEADER_TIMESTAMP = "X-ElectroCo-Timestamp";
    private static final String HEADER_SIGNATURE = "X-ElectroCo-Signature";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final RestClient restClient;
    private final String baseUrl;
    private final String signingSecret;
    private final Clock clock;

    @Autowired
    public ElectroCoAdapter(
            RestClient billerRestClient,
            BillerClientProperties properties,
            @Value("${paylink.billers.electroco.signing-secret:${ELECTROCO_SIGNING_SECRET:dev-electroco-v2-secret}}") String signingSecret) {
        this(billerRestClient, properties, signingSecret, Clock.systemUTC());
    }

    public ElectroCoAdapter(
            RestClient billerRestClient,
            BillerClientProperties properties,
            String signingSecret,
            Clock clock) {
        if (signingSecret == null || signingSecret.isBlank()) {
            throw new IllegalArgumentException("ElectroCo signing secret must not be blank");
        }
        this.restClient = billerRestClient;
        this.baseUrl = properties.electroco().baseUrl();
        this.signingSecret = signingSecret;
        this.clock = clock;
    }

    @Override
    public BillInquiryResult inquire(String billRef) {
        URI uri
                = UriComponentsBuilder.fromUriString(baseUrl)
                        .pathSegment("api", "v2", "bills", billRef)
                        .build()
                        .encode()
                        .toUri();
        String timestamp = currentTimestamp();
        String signature = computeSignature("GET", uri.getRawPath(), timestamp, "");

        try {
            ElectroCoInquiryResponse response
                    = restClient
                            .get()
                            .uri(uri)
                            .accept(MediaType.APPLICATION_JSON)
                            .header(HEADER_TIMESTAMP, timestamp)
                            .header(HEADER_SIGNATURE, signature)
                            .retrieve()
                            .body(ElectroCoInquiryResponse.class);

            if (response == null) {
                throw new IllegalStateException("Empty inquiry response from ElectroCo");
            }

            BigDecimal dueAmount = fromPiasters(response.amount_piasters());
            boolean isPayable = "OPEN".equalsIgnoreCase(response.bill_state());
            return new BillInquiryResult(BILLER_CODE, response.meter_id(), dueAmount, null, isPayable);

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
        long amountPiasters = toPiasters(request.amount());
        String requestBody
                = "{\"meter_id\":\""
                + escapeJson(request.billRef())
                + "\",\"amount_piasters\":"
                + amountPiasters
                + ",\"client_ref\":\""
                + escapeJson(request.paymentReference())
                + "\"}";

        URI uri
                = UriComponentsBuilder.fromUriString(baseUrl)
                        .pathSegment("api", "v2", "payments")
                        .build()
                        .encode()
                        .toUri();
        String timestamp = currentTimestamp();
        String signature = computeSignature("POST", uri.getRawPath(), timestamp, requestBody);

        try {
            ElectroCoPaymentResponse response
                    = restClient
                            .post()
                            .uri(uri)
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.APPLICATION_JSON)
                            .header(HEADER_TIMESTAMP, timestamp)
                            .header(HEADER_SIGNATURE, signature)
                            .body(requestBody)
                            .retrieve()
                            .body(ElectroCoPaymentResponse.class);

            if (response != null && "SETTLED".equalsIgnoreCase(response.payment_state())) {
                return new BillerPaymentResponse("COMPLETED", response.provider_tx_id(), null, null);
            }

            return new BillerPaymentResponse(
                    "UNKNOWN", null, "UNEXPECTED_RESPONSE", "Unexpected payment response from ElectroCo");

        } catch (HttpClientErrorException e) {
            ElectroCoErrorResponse errorBody = parseErrorBody(e);
            String errorCode
                    = errorBody != null && errorBody.code() != null
                    ? errorBody.code()
                    : "HTTP_" + e.getStatusCode().value();
            String errorMessage
                    = errorBody != null && errorBody.detail() != null
                    ? errorBody.detail()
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
        URI uri
                = UriComponentsBuilder.fromUriString(baseUrl)
                        .pathSegment("api", "v2", "payments", paymentReference)
                        .build()
                        .encode()
                        .toUri();
        String timestamp = currentTimestamp();
        String signature = computeSignature("GET", uri.getRawPath(), timestamp, "");

        try {
            ElectroCoPaymentResponse response
                    = restClient
                            .get()
                            .uri(uri)
                            .accept(MediaType.APPLICATION_JSON)
                            .header(HEADER_TIMESTAMP, timestamp)
                            .header(HEADER_SIGNATURE, signature)
                            .retrieve()
                            .body(ElectroCoPaymentResponse.class);

            if (response == null || response.payment_state() == null) {
                return new BillerPaymentResponse(
                        "UNKNOWN", null, "EMPTY_STATUS", "Empty status from ElectroCo");
            }
            if ("SETTLED".equalsIgnoreCase(response.payment_state())) {
                return new BillerPaymentResponse("COMPLETED", response.provider_tx_id(), null, null);
            }
            if ("FAILED".equalsIgnoreCase(response.payment_state())
                    || "DECLINED".equalsIgnoreCase(response.payment_state())) {
                return new BillerPaymentResponse(
                        "FAILED", null, "BILL_REJECTED", "ElectroCo payment failed");
            }
            return new BillerPaymentResponse(
                    "UNKNOWN", null, "STATUS_PENDING", "Status: " + response.payment_state());
        } catch (RestClientException e) {
            return new BillerPaymentResponse(
                    "UNKNOWN", null, "STATUS_CHECK_FAILED", "Could not verify ElectroCo status");
        }
    }

    @Override
    public BillerPaymentResponse handleCallback(BillerCallbackPayload callback) {
        throw new UnsupportedOperationException("ElectroCo is synchronous and does not use callbacks");
    }

    private long toPiasters(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("Payment amount must not be null");
        }
        long piasters;
        try {
            piasters = amount.movePointRight(2).longValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(
                    "Payment amount must have at most 2 decimal places: " + amount, e);
        }
        if (piasters <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero: " + amount);
        }
        return piasters;
    }

    private BigDecimal fromPiasters(Long piasters) {
        if (piasters == null || piasters < 0) {
            throw new IllegalStateException("Invalid amount_piasters from ElectroCo: " + piasters);
        }
        return BigDecimal.valueOf(piasters, 2);
    }

    private String currentTimestamp() {
        return String.valueOf(clock.instant().getEpochSecond());
    }

    private String computeSignature(String method, String path, String timestamp, String body) {
        try {
            String canonical = method + "\n" + path + "\n" + timestamp + "\n" + body;
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign ElectroCo v2 request", e);
        }
    }

    private String escapeJson(String input) {
        if (input == null) {
            throw new IllegalArgumentException("Required ElectroCo request field must not be null");
        }
        StringBuilder out = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '\\' ->
                    out.append("\\\\");
                case '"' ->
                    out.append("\\\"");
                case '\b' ->
                    out.append("\\b");
                case '\f' ->
                    out.append("\\f");
                case '\n' ->
                    out.append("\\n");
                case '\r' ->
                    out.append("\\r");
                case '\t' ->
                    out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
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

    private record ElectroCoInquiryResponse(String meter_id, Long amount_piasters, String bill_state) {}

    private record ElectroCoPaymentResponse(
            String payment_state,
            String provider_tx_id,
            String client_ref,
            String meter_id,
            Long paid_piasters) {}

    private record ElectroCoErrorResponse(
            String payment_state, String code, String client_ref, String detail) {}
}
