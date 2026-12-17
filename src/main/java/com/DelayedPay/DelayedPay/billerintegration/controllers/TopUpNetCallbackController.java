package com.DelayedPay.DelayedPay.billerintegration.controllers;

import com.DelayedPay.DelayedPay.billerintegration.adapters.TopUpNetAdapter;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/callbacks")
public class TopUpNetCallbackController {

  private static final Logger log = LoggerFactory.getLogger(TopUpNetCallbackController.class);

  private final TopUpNetAdapter topUpNetAdapter;
  private final ObjectProvider<AsyncBillerCallbackHandler> callbackHandlerProvider;

  public TopUpNetCallbackController(
      TopUpNetAdapter topUpNetAdapter,
      ObjectProvider<AsyncBillerCallbackHandler> callbackHandlerProvider) {
    this.topUpNetAdapter = topUpNetAdapter;
    this.callbackHandlerProvider = callbackHandlerProvider;
  }

  @PostMapping("/topupnet")
  public ResponseEntity<Void> receiveTopUpNetCallback(@RequestBody TopUpNetWebhookRequest body) {
    if (body == null || isBlank(body.reference()) || isBlank(body.status())) {
      return ResponseEntity.badRequest().build();
    }

    String reference = body.reference().trim();
    String status = body.status().trim();
    String callbackId =
        !isBlank(body.providerTxId())
            ? body.providerTxId().trim()
            : reference + "-" + status.toLowerCase(Locale.ROOT);

    BillerCallbackPayload payload =
        new BillerCallbackPayload(callbackId, reference, status, body.reason());

    BillerPaymentResponse normalized = topUpNetAdapter.handleCallback(payload);

    AsyncBillerCallbackHandler handler = callbackHandlerProvider.getIfAvailable();
    if (handler == null) {
      log.warn("No AsyncBillerCallbackHandler registered; returning 503 for ref={}", reference);
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }

    handler.onCallbackProcessed("TOPUPNET", payload, normalized);
    return ResponseEntity.ok().build();
  }

  private boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  public record TopUpNetWebhookRequest(
      String reference, String status, String providerTxId, String reason) {}
}
