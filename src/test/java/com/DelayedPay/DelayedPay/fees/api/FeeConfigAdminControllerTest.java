package com.DelayedPay.DelayedPay.fees.api;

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
import com.DelayedPay.DelayedPay.fees.application.FeeConfigAdminService;
import com.DelayedPay.DelayedPay.fees.domain.FeeConfig;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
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

@WebMvcTest(FeeConfigAdminController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ClockConfig.class})
class FeeConfigAdminControllerTest {

  private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-1111-1111-111111111101");

  @Autowired private MockMvc mockMvc;

  @MockitoBean private FeeConfigAdminService service;
  @MockitoBean private AuditLogger auditLogger;
  @MockitoBean private JwtTokenProvider jwtTokenProvider;

  @Test
  void adminCanReadCurrentFeeConfiguration() throws Exception {
    when(service.current()).thenReturn(sampleConfig());

    mockMvc
        .perform(
            get("/api/v1/admin/fee-config").with(authentication(authenticationFor(Role.ADMIN))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fixedFee").value(2.50))
        .andExpect(jsonPath("$.percentageRate").value(0.015))
        .andExpect(jsonPath("$.commissionRate").value(0.40))
        .andExpect(jsonPath("$.promoBillerCode").value("ELECTROCO"))
        .andExpect(jsonPath("$.promoStart").value("2026-12-01"))
        .andExpect(jsonPath("$.promoEnd").value("2026-12-31"));
  }

  @Test
  void adminCanUpdateFeeConfigurationAndActorComesFromJwt() throws Exception {
    when(service.update(eq(ADMIN_ID), org.mockito.ArgumentMatchers.any(FeeConfig.class)))
        .thenReturn(sampleConfig());

    mockMvc
        .perform(
            put("/api/v1/admin/fee-config")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fixedFee": 2.50,
                      "percentageRate": 0.015,
                      "minPercentageFee": 1.00,
                      "tierThreshold": 200.00,
                      "lowTierFee": 2.00,
                      "highTierFee": 4.00,
                      "promoBillerCode": "ELECTROCO",
                      "promoStart": "2026-12-01",
                      "promoEnd": "2026-12-31",
                      "commissionRate": 0.40
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fixedFee").value(2.50));

    ArgumentCaptor<FeeConfig> captor = ArgumentCaptor.forClass(FeeConfig.class);
    verify(service).update(eq(ADMIN_ID), captor.capture());
    FeeConfig request = captor.getValue();
    assertEquals(0, request.fixedFee().compareTo(new BigDecimal("2.50")));
    assertEquals(0, request.percentageRate().compareTo(new BigDecimal("0.015")));
    assertEquals(0, request.commissionRate().compareTo(new BigDecimal("0.40")));
    assertEquals("ELECTROCO", request.promoBillerCode());
    assertEquals(LocalDate.of(2026, 12, 1), request.promoStart());
    assertEquals(LocalDate.of(2026, 12, 31), request.promoEnd());
  }

  @Test
  void invalidConfigurationReturnsBadRequest() throws Exception {
    when(service.update(eq(ADMIN_ID), org.mockito.ArgumentMatchers.any(FeeConfig.class)))
        .thenThrow(new IllegalArgumentException("commissionRate must be between 0 and 1"));

    mockMvc
        .perform(
            put("/api/v1/admin/fee-config")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fixedFee": 2.50,
                      "percentageRate": 0.015,
                      "minPercentageFee": 1.00,
                      "tierThreshold": 200.00,
                      "lowTierFee": 2.00,
                      "highTierFee": 4.00,
                      "commissionRate": 1.50
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
        .andExpect(jsonPath("$.message").value("commissionRate must be between 0 and 1"));
  }

  @Test
  void customerAndAgentAreForbidden() throws Exception {
    for (Role role : List.of(Role.CUSTOMER, Role.AGENT)) {
      mockMvc
          .perform(get("/api/v1/admin/fee-config").with(authentication(authenticationFor(role))))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.error").value("FORBIDDEN"));
      mockMvc
          .perform(
              put("/api/v1/admin/fee-config")
                  .with(authentication(authenticationFor(role)))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{}"))
          .andExpect(status().isForbidden());
    }

    verifyNoInteractions(service);
  }

  @Test
  void unauthenticatedRequestsAreRejected() throws Exception {
    mockMvc.perform(get("/api/v1/admin/fee-config")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            put("/api/v1/admin/fee-config").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(service);
  }

  private static FeeConfig sampleConfig() {
    return new FeeConfig(
        new BigDecimal("2.50"),
        new BigDecimal("0.015"),
        new BigDecimal("1.00"),
        new BigDecimal("200.00"),
        new BigDecimal("2.00"),
        new BigDecimal("4.00"),
        "ELECTROCO",
        LocalDate.of(2026, 12, 1),
        LocalDate.of(2026, 12, 31),
        new BigDecimal("0.40"));
  }

  private static Authentication authenticationFor(Role role) {
    return new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(ADMIN_ID, "admin", role, null),
        null,
        List.of(new SimpleGrantedAuthority(role.authority())));
  }
}
