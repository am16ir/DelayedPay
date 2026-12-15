package com.DelayedPay.DelayedPay.billerintegration.controllers;

import com.DelayedPay.DelayedPay.billerintegration.adapters.TopUpNetAdapter;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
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
    String callbackId =
        (body.providerTxId() != null && !body.providerTxId().isBlank())
            ? body.providerTxId()
            : body.reference() + "-" + body.status();

    BillerCallbackPayload payload =
        new BillerCallbackPayload(callbackId, body.reference(), body.status(), body.reason());

    BillerPaymentResponse normalized = topUpNetAdapter.handleCallback(payload);

    AsyncBillerCallbackHandler handler = callbackHandlerProvider.getIfAvailable();
    if (handler != null) {
      handler.onCallbackProcessed("TOPUPNET", payload, normalized);
    } else {
      log.warn(
          "No AsyncBillerCallbackHandler bean registered yet; received TopUpNet callback ref={} status={}",
          payload.paymentReference(),
          normalized.status());
    }

    return ResponseEntity.ok().build();
  }

  public record TopUpNetWebhookRequest(
      String reference, String status, String providerTxId, String reason) {}
}
