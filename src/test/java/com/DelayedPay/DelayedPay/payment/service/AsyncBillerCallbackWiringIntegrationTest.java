package com.DelayedPay.DelayedPay.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.DelayedPay.DelayedPay.billerintegration.controllers.AsyncBillerCallbackHandler;
import com.DelayedPay.DelayedPay.billerintegration.controllers.TopUpNetCallbackController;
import com.DelayedPay.DelayedPay.billerintegration.controllers.TopUpNetCallbackController.TopUpNetWebhookRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;

@SpringBootTest
class AsyncBillerCallbackWiringIntegrationTest {

  @Autowired private TopUpNetCallbackController callbackController;
  @Autowired private AsyncBillerCallbackHandler callbackHandler;

  @Value("${paylink.billers.topupnet.webhook-secret}")
  private String webhookSecret;

  @Test
  void topUpNetCallbackControllerUsesRegisteredHandlerInsteadOf503() {
    assertNotNull(callbackHandler);

    ResponseEntity<Void> response =
        callbackController.receiveTopUpNetCallback(
            webhookSecret,
            new TopUpNetWebhookRequest(
                "PAY-CALLBACK-WIRING-UNKNOWN", "success", "TOPUP-WIRING-TX", null));

    assertEquals(200, response.getStatusCode().value());
  }
}
