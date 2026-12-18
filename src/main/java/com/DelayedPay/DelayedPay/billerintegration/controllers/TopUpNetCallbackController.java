package com.DelayedPay.DelayedPay.billerintegration.controllers;

import com.DelayedPay.DelayedPay.billerintegration.adapters.TopUpNetAdapter;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/callbacks")
@Tag(name = "TopUpNet Callback", description = "Asynchronous TopUpNet webhook callback endpoint")
public class TopUpNetCallbackController {

  public static final String WEBHOOK_SECRET_HEADER = "X-TopUpNet-Webhook-Secret";

  private static final Logger log = LoggerFactory.getLogger(TopUpNetCallbackController.class);

  private final TopUpNetAdapter topUpNetAdapter;
  private final ObjectProvider<AsyncBillerCallbackHandler> callbackHandlerProvider;
  private final String webhookSecret;

  public TopUpNetCallbackController(
      TopUpNetAdapter topUpNetAdapter,
      ObjectProvider<AsyncBillerCallbackHandler> callbackHandlerProvider,
      @Value("${paylink.billers.topupnet.webhook-secret:}") String webhookSecret) {
    this.topUpNetAdapter = topUpNetAdapter;
    this.callbackHandlerProvider = callbackHandlerProvider;
    this.webhookSecret = webhookSecret;
  }

  @PostMapping("/topupnet")
  @Operation(
      summary = "Receive a TopUpNet asynchronous payment callback",
      description =
          "Authenticated by the X-TopUpNet-Webhook-Secret webhook header instead of a PayLink user"
              + " JWT. Normalizes the biller callback status and resolves the payment through the"
              + " registered AsyncBillerCallbackHandler.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Callback accepted"),
    @ApiResponse(
        responseCode = "400",
        description = "Request body is null or reference/status is blank"),
    @ApiResponse(
        responseCode = "401",
        description = "Missing or invalid X-TopUpNet-Webhook-Secret header"),
    @ApiResponse(
        responseCode = "503",
        description = "No AsyncBillerCallbackHandler bean is registered")
  })
  public ResponseEntity<Void> receiveTopUpNetCallback(
      @Parameter(
              description =
                  "Shared webhook secret configured by paylink.billers.topupnet.webhook-secret"
                      + " (TOPUPNET_WEBHOOK_SECRET)",
              required = true)
          @RequestHeader(value = WEBHOOK_SECRET_HEADER, required = false)
          String providedWebhookSecret,
      @RequestBody TopUpNetWebhookRequest body) {
    if (!isValidWebhookSecret(providedWebhookSecret)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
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

  private boolean isValidWebhookSecret(String providedSecret) {
    if (webhookSecret == null || webhookSecret.isBlank() || providedSecret == null) {
      return false;
    }
    return MessageDigest.isEqual(
        providedSecret.getBytes(StandardCharsets.UTF_8),
        webhookSecret.getBytes(StandardCharsets.UTF_8));
  }

  private boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  public record TopUpNetWebhookRequest(
      @Schema(
              description = "PayLink payment reference",
              example = "PAY-1",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String reference,
      @Schema(
              description = "Normalized biller callback status, such as success or failed",
              example = "success",
              requiredMode = Schema.RequiredMode.REQUIRED)
          String status,
      @Schema(description = "Provider transaction ID", example = "TX-1") String providerTxId,
      @Schema(description = "Optional failure reason", example = "Biller declined payment")
          String reason) {}
}
