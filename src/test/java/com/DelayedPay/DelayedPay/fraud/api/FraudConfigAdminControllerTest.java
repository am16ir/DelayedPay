package com.DelayedPay.DelayedPay.fraud.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.auth.JwtAuthenticationFilter;
import com.DelayedPay.DelayedPay.auth.JwtTokenProvider;
import com.DelayedPay.DelayedPay.auth.Role;
import com.DelayedPay.DelayedPay.auth.SecurityConfig;
import com.DelayedPay.DelayedPay.fraud.application.LimitConfigAdminService;
import com.DelayedPay.DelayedPay.fraud.application.VelocityConfigAdminService;
import com.DelayedPay.DelayedPay.fraud.config.VelocityConfig;
import com.DelayedPay.DelayedPay.fraud.domain.LimitConfig;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(FraudConfigAdminController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ClockConfig.class})
class FraudConfigAdminControllerTest {

  private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-1111-1111-111111111101");

  @Autowired private MockMvc mockMvc;

  @MockitoBean private LimitConfigAdminService limitConfigService;
  @MockitoBean private VelocityConfigAdminService velocityConfigService;
  @MockitoBean private AuditLogger auditLogger;
  @MockitoBean private JwtTokenProvider jwtTokenProvider;

  @Test
  void adminCanReadLimitConfiguration() throws Exception {
    when(limitConfigService.current()).thenReturn(sampleLimitConfig());

    mockMvc
        .perform(
            get("/api/v1/admin/limit-config").with(authentication(authenticationFor(Role.ADMIN))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.minSinglePayment").value(5.00))
        .andExpect(jsonPath("$.maxSinglePayment").value(10000.00))
        .andExpect(jsonPath("$.basicDailyLimit").value(5000.00))
        .andExpect(jsonPath("$.verifiedDailyLimit").value(30000.00))
        .andExpect(jsonPath("$.terminalDailyLimit").value(30000.00));
  }

  @Test
  void adminCanUpdateLimitConfigurationAndActorComesFromJwt() throws Exception {
    when(limitConfigService.update(
            eq(ADMIN_ID), org.mockito.ArgumentMatchers.any(LimitConfig.class)))
        .thenReturn(sampleLimitConfig());

    mockMvc
        .perform(
            put("/api/v1/admin/limit-config")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "minSinglePayment": 5.00,
                      "maxSinglePayment": 10000.00,
                      "basicDailyLimit": 5000.00,
                      "verifiedDailyLimit": 30000.00,
                      "terminalDailyLimit": 30000.00
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.maxSinglePayment").value(10000.00));

    ArgumentCaptor<LimitConfig> captor = ArgumentCaptor.forClass(LimitConfig.class);
    verify(limitConfigService).update(eq(ADMIN_ID), captor.capture());
    LimitConfig request = captor.getValue();
    assertEquals(0, request.minSinglePayment().compareTo(new BigDecimal("5.00")));
    assertEquals(0, request.verifiedDailyLimit().compareTo(new BigDecimal("30000.00")));
  }

  @Test
  void invalidLimitsReturnBadRequest() throws Exception {
    when(limitConfigService.update(
            eq(ADMIN_ID), org.mockito.ArgumentMatchers.any(LimitConfig.class)))
        .thenThrow(new IllegalArgumentException("maxSinglePayment must be >= minSinglePayment"));

    mockMvc
        .perform(
            put("/api/v1/admin/limit-config")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "minSinglePayment": 500.00,
                      "maxSinglePayment": 100.00,
                      "basicDailyLimit": 5000.00,
                      "verifiedDailyLimit": 30000.00,
                      "terminalDailyLimit": 30000.00
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
  }

  @Test
  void adminCanReadAndUpdateVelocityConfiguration() throws Exception {
    VelocityConfig config = new VelocityConfig(5, 60, 10);
    when(velocityConfigService.current()).thenReturn(config);
    when(velocityConfigService.update(
            eq(ADMIN_ID), org.mockito.ArgumentMatchers.any(VelocityConfig.class)))
        .thenReturn(new VelocityConfig(8, 120, 20));

    mockMvc
        .perform(
            get("/api/v1/admin/velocity-config")
                .with(authentication(authenticationFor(Role.ADMIN))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.maxAttempts").value(5))
        .andExpect(jsonPath("$.windowSeconds").value(60))
        .andExpect(jsonPath("$.blockMinutes").value(10));

    mockMvc
        .perform(
            put("/api/v1/admin/velocity-config")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"maxAttempts\":8,\"windowSeconds\":120,\"blockMinutes\":20}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.maxAttempts").value(8))
        .andExpect(jsonPath("$.windowSeconds").value(120))
        .andExpect(jsonPath("$.blockMinutes").value(20));

    verify(velocityConfigService).update(ADMIN_ID, new VelocityConfig(8, 120, 20));
  }

  @Test
  void invalidVelocityConfigReturnsBadRequest() throws Exception {
    when(velocityConfigService.update(
            eq(ADMIN_ID), org.mockito.ArgumentMatchers.any(VelocityConfig.class)))
        .thenThrow(new IllegalArgumentException("maxAttempts must be greater than zero"));

    mockMvc
        .perform(
            put("/api/v1/admin/velocity-config")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"maxAttempts\":0,\"windowSeconds\":60,\"blockMinutes\":10}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
  }

  @Test
  void customerAndAgentAreForbiddenFromAllConfigEndpoints() throws Exception {
    for (Role role : List.of(Role.CUSTOMER, Role.AGENT)) {
      mockMvc
          .perform(get("/api/v1/admin/limit-config").with(authentication(authenticationFor(role))))
          .andExpect(status().isForbidden());
      mockMvc
          .perform(
              put("/api/v1/admin/limit-config")
                  .with(authentication(authenticationFor(role)))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{}"))
          .andExpect(status().isForbidden());
      mockMvc
          .perform(
              get("/api/v1/admin/velocity-config").with(authentication(authenticationFor(role))))
          .andExpect(status().isForbidden());
      mockMvc
          .perform(
              put("/api/v1/admin/velocity-config")
                  .with(authentication(authenticationFor(role)))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{}"))
          .andExpect(status().isForbidden());
    }

    verifyNoInteractions(limitConfigService, velocityConfigService);
  }

  @Test
  void unauthenticatedRequestsAreRejected() throws Exception {
    mockMvc.perform(get("/api/v1/admin/limit-config")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            put("/api/v1/admin/limit-config").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/admin/velocity-config")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            put("/api/v1/admin/velocity-config")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(limitConfigService, velocityConfigService);
  }

  private static LimitConfig sampleLimitConfig() {
    return new LimitConfig(
        new BigDecimal("5.00"),
        new BigDecimal("10000.00"),
        new BigDecimal("5000.00"),
        new BigDecimal("30000.00"),
        new BigDecimal("30000.00"));
  }

  private static Authentication authenticationFor(Role role) {
    return new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(ADMIN_ID, "admin", role, null),
        null,
        List.of(new SimpleGrantedAuthority(role.authority())));
  }
}
