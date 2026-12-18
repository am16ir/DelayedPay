package com.DelayedPay.DelayedPay.billerintegration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.billerintegration.adapters.TopUpNetAdapter;
import com.DelayedPay.DelayedPay.billerintegration.controllers.AsyncBillerCallbackHandler;
import com.DelayedPay.DelayedPay.billerintegration.controllers.TopUpNetCallbackController;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class TopUpNetCallbackControllerTest {

  private static final String WEBHOOK_SECRET = "test-webhook-secret";

  private TopUpNetAdapter topUpNetAdapter;
  private ObjectProvider<AsyncBillerCallbackHandler> callbackHandlerProvider;
  private AsyncBillerCallbackHandler callbackHandler;
  private MockMvc mockMvc;

  @SuppressWarnings("unchecked")
  @BeforeEach
  void setUp() {
    topUpNetAdapter = mock(TopUpNetAdapter.class);
    callbackHandlerProvider = mock(ObjectProvider.class);
    callbackHandler = mock(AsyncBillerCallbackHandler.class);

    TopUpNetCallbackController controller =
        new TopUpNetCallbackController(topUpNetAdapter, callbackHandlerProvider, WEBHOOK_SECRET);
    mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
  }

  @Test
  void receiveCallback_whenReferenceOrStatusBlank_returns400() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, WEBHOOK_SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"  \",\"status\":\"success\"}"))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, WEBHOOK_SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"PAY-1\",\"status\":\"\"}"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(topUpNetAdapter, callbackHandler);
  }

  @Test
  void receiveCallback_whenProviderTxIdMissing_buildsLowercaseTrimmedFallbackIdAndReturns200()
      throws Exception {
    BillerPaymentResponse normalized =
        new BillerPaymentResponse("COMPLETED", "PAY-1-success", null, null);
    when(topUpNetAdapter.handleCallback(any())).thenReturn(normalized);
    when(callbackHandlerProvider.getIfAvailable()).thenReturn(callbackHandler);

    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, WEBHOOK_SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"  PAY-1  \",\"status\":\"  SUCCESS  \"}"))
        .andExpect(status().isOk());

    ArgumentCaptor<BillerCallbackPayload> captor =
        ArgumentCaptor.forClass(BillerCallbackPayload.class);
    verify(callbackHandler).onCallbackProcessed(eq("TOPUPNET"), captor.capture(), eq(normalized));

    assertThat(captor.getValue().callbackId()).isEqualTo("PAY-1-success");
    assertThat(captor.getValue().paymentReference()).isEqualTo("PAY-1");
    assertThat(captor.getValue().status()).isEqualTo("SUCCESS");
  }

  @Test
  void receiveCallback_whenProviderTxIdPresent_trimsIdAndDelegatesToHandler() throws Exception {
    BillerPaymentResponse normalized =
        new BillerPaymentResponse("FAILED", "TX-99", "TOPUP_FAILED", "Declined");
    when(topUpNetAdapter.handleCallback(any())).thenReturn(normalized);
    when(callbackHandlerProvider.getIfAvailable()).thenReturn(callbackHandler);

    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, WEBHOOK_SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"reference\":\"PAY-2\",\"status\":\"failed\",\"providerTxId\":\"  TX-99  \",\"reason\":\"Declined\"}"))
        .andExpect(status().isOk());

    ArgumentCaptor<BillerCallbackPayload> captor =
        ArgumentCaptor.forClass(BillerCallbackPayload.class);
    verify(callbackHandler).onCallbackProcessed(eq("TOPUPNET"), captor.capture(), eq(normalized));

    assertThat(captor.getValue().callbackId()).isEqualTo("TX-99");
    assertThat(captor.getValue().reason()).isEqualTo("Declined");
  }

  @Test
  void receiveCallback_whenNoHandlerRegistered_returns503() throws Exception {
    when(topUpNetAdapter.handleCallback(any()))
        .thenReturn(new BillerPaymentResponse("COMPLETED", "TX-1", null, null));
    when(callbackHandlerProvider.getIfAvailable()).thenReturn(null);

    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, WEBHOOK_SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"reference\":\"PAY-3\",\"status\":\"success\",\"providerTxId\":\"TX-1\"}"))
        .andExpect(status().isServiceUnavailable());
  }

  @Test
  void receiveCallback_whenWebhookSecretMissingOrWrong_returns401() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"PAY-4\",\"status\":\"success\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, "wrong-webhook-secret")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"PAY-4\",\"status\":\"success\"}"))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(topUpNetAdapter, callbackHandler);
  }

  @Test
  void receiveCallback_whenConfiguredSecretBlank_failsClosedWith401() throws Exception {
    TopUpNetCallbackController controller =
        new TopUpNetCallbackController(topUpNetAdapter, callbackHandlerProvider, "  ");
    MockMvc blankSecretMvc = MockMvcBuilders.standaloneSetup(controller).build();

    blankSecretMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, "anything")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"PAY-5\",\"status\":\"success\"}"))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(topUpNetAdapter, callbackHandler);
  }
}
