package com.DelayedPay.DelayedPay.reconciliation.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.auth.JwtAuthenticationFilter;
import com.DelayedPay.DelayedPay.auth.JwtTokenProvider;
import com.DelayedPay.DelayedPay.auth.Role;
import com.DelayedPay.DelayedPay.auth.SecurityConfig;
import com.DelayedPay.DelayedPay.reconciliation.service.SettlementCsvParser;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReconciliationAdminController.class)
@Import({
  SecurityConfig.class,
  JwtAuthenticationFilter.class,
  ClockConfig.class,
  SettlementCsvParser.class
})
class ReconciliationAdminControllerUnavailableTest {

  private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111101");

  @Autowired private MockMvc mockMvc;

  @MockitoBean private AuditLogger auditLogger;
  @MockitoBean private JwtTokenProvider jwtTokenProvider;

  @Test
  void validRequestReturnsServiceUnavailableWhenReconciliationServiceBeanIsAbsent()
      throws Exception {
    String validBody =
        "{\"billerCode\":\"ELECTROCO\",\"settlementDate\":\"2026-12-17\",\"csvContent\":"
            + "\"paymentReference,billerReference,amount,status\\nPAY-1,ELC-1,100.00,SETTLED\\n\"}";

    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/run")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody))
        .andExpect(status().isServiceUnavailable());
  }

  private static Authentication authenticationFor(Role role) {
    return new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(USER_ID, "01012345678", role, null),
        null,
        List.of(new SimpleGrantedAuthority(role.authority())));
  }
}
