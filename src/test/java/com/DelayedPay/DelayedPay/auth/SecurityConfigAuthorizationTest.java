package com.DelayedPay.DelayedPay.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.billercatalog.api.BillerAdminController;
import com.DelayedPay.DelayedPay.billercatalog.application.BillerAdminService;
import com.DelayedPay.DelayedPay.billercatalog.domain.Biller;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerAlreadyExistsException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.adapters.TopUpNetAdapter;
import com.DelayedPay.DelayedPay.billerintegration.controllers.AsyncBillerCallbackHandler;
import com.DelayedPay.DelayedPay.billerintegration.controllers.TopUpNetCallbackController;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({BillerAdminController.class, TopUpNetCallbackController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ClockConfig.class})
@TestPropertySource(
    properties = "paylink.billers.topupnet.webhook-secret=security-test-webhook-secret")
class SecurityConfigAuthorizationTest {

  private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final String WEBHOOK_SECRET = "security-test-webhook-secret";

  @Autowired private MockMvc mockMvc;

  @MockitoBean private BillerAdminService billerAdminService;
  @MockitoBean private TopUpNetAdapter topUpNetAdapter;
  @MockitoBean private AsyncBillerCallbackHandler callbackHandler;
  @MockitoBean private AuditLogger auditLogger;
  @MockitoBean private JwtTokenProvider jwtTokenProvider;

  @Test
  void adminCanAccessBillerAdminEndpoints() throws Exception {
    when(billerAdminService.add(eq("admin-1"), any(Biller.class), eq("FIXED")))
        .thenReturn(new Biller("TEST", "Test Biller", "UTILITY", "v1", true));

    mockMvc
        .perform(
            post("/api/admin/billers")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .header("X-Actor-Id", "admin-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\"TEST\",\"name\":\"Test Biller\",\"category\":\"UTILITY\",\"apiVersion\":\"v1\",\"feeType\":\"FIXED\"}"))
        .andExpect(status().isCreated());

    verify(billerAdminService).add(eq("admin-1"), any(Biller.class), eq("FIXED"));
  }

  @Test
  void adminCanListAllBillersIncludingDisabledOnes() throws Exception {
    when(billerAdminService.listAll())
        .thenReturn(
            List.of(
                new Biller("ELECTROCO", "ElectroCo", "ELECTRICITY", "v1", true),
                new Biller("AQUACO", "AquaCo", "WATER", "v1", false)));

    mockMvc
        .perform(get("/api/admin/billers").with(authentication(authenticationFor(Role.ADMIN))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[1].code").value("AQUACO"))
        .andExpect(jsonPath("$[1].active").value(false));
  }

  @Test
  void customerAndAgentAreForbiddenFromListingAllBillers() throws Exception {
    for (Role role : List.of(Role.CUSTOMER, Role.AGENT)) {
      mockMvc
          .perform(get("/api/admin/billers").with(authentication(authenticationFor(role))))
          .andExpect(status().isForbidden());
    }

    verifyNoInteractions(billerAdminService);
  }

  @Test
  void customerAndAgentAreForbiddenFromBillerAdminEndpoints() throws Exception {
    for (Role role : List.of(Role.CUSTOMER, Role.AGENT)) {
      mockMvc
          .perform(
              post("/api/admin/billers")
                  .with(authentication(authenticationFor(role)))
                  .header("X-Actor-Id", "non-admin")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      "{\"code\":\"TEST\",\"name\":\"Test Biller\",\"category\":\"UTILITY\",\"apiVersion\":\"v1\",\"feeType\":\"FIXED\"}"))
          .andExpect(status().isForbidden());
    }

    verifyNoInteractions(billerAdminService);
  }

  @Test
  void unauthenticatedRequestToBillerAdminEndpointIsUnauthorized() throws Exception {
    mockMvc
        .perform(
            post("/api/admin/billers")
                .header("X-Actor-Id", "anonymous")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\"TEST\",\"name\":\"Test Biller\",\"category\":\"UTILITY\",\"apiVersion\":\"v1\",\"feeType\":\"FIXED\"}"))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(billerAdminService);
  }

  @Test
  void adminAddDuplicateBillerReturnsConflictJson() throws Exception {
    when(billerAdminService.add(eq("admin-1"), any(Biller.class), eq("FIXED")))
        .thenThrow(new BillerAlreadyExistsException("TEST"));

    mockMvc
        .perform(
            post("/api/admin/billers")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .header("X-Actor-Id", "admin-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\"TEST\",\"name\":\"Test Biller\",\"category\":\"UTILITY\",\"apiVersion\":\"v1\",\"feeType\":\"FIXED\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.error").value("BILLER_ALREADY_EXISTS"))
        .andExpect(jsonPath("$.path").value("/api/admin/billers"));
  }

  @Test
  void adminEditUnknownBillerReturnsNotFoundJson() throws Exception {
    when(billerAdminService.edit(
            eq("admin-1"), eq("NOPE"), eq("Missing Biller"), eq("UTILITY"), eq("v1")))
        .thenThrow(new BillerNotFoundException("NOPE"));

    mockMvc
        .perform(
            put("/api/admin/billers/{code}", "NOPE")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .header("X-Actor-Id", "admin-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"Missing Biller\",\"category\":\"UTILITY\",\"apiVersion\":\"v1\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.error").value("BILLER_NOT_FOUND"))
        .andExpect(jsonPath("$.path").value("/api/admin/billers/NOPE"));
  }

  @Test
  void adminAddBillerWithInvalidFeeTypeReturnsBadRequestJson() throws Exception {
    when(billerAdminService.add(eq("admin-1"), any(Biller.class), eq("UNKNOWN")))
        .thenThrow(
            new IllegalArgumentException("feeType must be one of [FIXED, PERCENTAGE, TIERED]"));

    mockMvc
        .perform(
            post("/api/admin/billers")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .header("X-Actor-Id", "admin-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"code\":\"TEST\",\"name\":\"Test Biller\",\"category\":\"UTILITY\",\"apiVersion\":\"v1\",\"feeType\":\"UNKNOWN\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
        .andExpect(jsonPath("$.path").value("/api/admin/billers"));
  }

  @Test
  void callbackWorksWithoutUserJwtWhenWebhookSecretIsValid() throws Exception {
    when(topUpNetAdapter.handleCallback(any(BillerCallbackPayload.class)))
        .thenReturn(new BillerPaymentResponse("COMPLETED", "TX-1", null, null));

    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, WEBHOOK_SECRET)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"reference\":\"PAY-1\",\"status\":\"success\",\"providerTxId\":\"TX-1\"}"))
        .andExpect(status().isOk());

    verify(topUpNetAdapter).handleCallback(any(BillerCallbackPayload.class));
    verify(callbackHandler).onCallbackProcessed(eq("TOPUPNET"), any(), any());
  }

  @Test
  void callbackReturnsUnauthorizedWhenWebhookSecretIsMissingOrWrong() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"PAY-2\",\"status\":\"success\"}"))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(
            post("/api/v1/callbacks/topupnet")
                .header(TopUpNetCallbackController.WEBHOOK_SECRET_HEADER, "wrong-secret")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"PAY-2\",\"status\":\"success\"}"))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(topUpNetAdapter, callbackHandler);
  }

  private static Authentication authenticationFor(Role role) {
    return new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(USER_ID, "TEST-USER", role, null),
        null,
        List.of(new SimpleGrantedAuthority(role.authority())));
  }
}
