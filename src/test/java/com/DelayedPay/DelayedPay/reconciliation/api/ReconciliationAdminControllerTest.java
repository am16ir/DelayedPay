package com.DelayedPay.DelayedPay.reconciliation.api;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.auth.JwtAuthenticationFilter;
import com.DelayedPay.DelayedPay.auth.JwtTokenProvider;
import com.DelayedPay.DelayedPay.auth.Role;
import com.DelayedPay.DelayedPay.auth.SecurityConfig;
import com.DelayedPay.DelayedPay.reconciliation.domain.ReconciliationReport;
import com.DelayedPay.DelayedPay.reconciliation.domain.SettlementRecord;
import com.DelayedPay.DelayedPay.reconciliation.service.ReconciliationService;
import com.DelayedPay.DelayedPay.reconciliation.service.SettlementCsvParser;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
class ReconciliationAdminControllerTest {

  private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111101");
  private static final LocalDate SETTLEMENT_DATE = LocalDate.of(2026, 12, 17);
  private static final String CSV =
      "paymentReference,billerReference,amount,status\nPAY-1,ELC-1,100.00,SETTLED\n";
  private static final String VALID_BODY =
      "{\"billerCode\":\"ELECTROCO\",\"settlementDate\":\"2026-12-17\",\"csvContent\":"
          + "\"paymentReference,billerReference,amount,status\\nPAY-1,ELC-1,100.00,SETTLED\\n\"}";

  @Autowired private MockMvc mockMvc;

  @MockitoBean private ReconciliationService reconciliationService;
  @MockitoBean private AuditLogger auditLogger;
  @MockitoBean private JwtTokenProvider jwtTokenProvider;

  @Test
  void adminCanRunReconciliationAndReceivesReport() throws Exception {
    List<SettlementRecord> expectedRecords =
        List.of(new SettlementRecord("PAY-1", "ELC-1", new BigDecimal("100.00"), "SETTLED"));
    when(reconciliationService.reconcile(eq("ELECTROCO"), eq(SETTLEMENT_DATE), eq(expectedRecords)))
        .thenReturn(
            new ReconciliationReport(
                "ELECTROCO",
                SETTLEMENT_DATE,
                1,
                1,
                1,
                0,
                0,
                List.of(),
                Instant.parse("2026-12-18T00:05:00Z")));

    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/run")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_BODY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.billerCode").value("ELECTROCO"))
        .andExpect(jsonPath("$.settlementDate").value("2026-12-17"))
        .andExpect(jsonPath("$.matchedCount").value(1))
        .andExpect(jsonPath("$.discrepancies.length()").value(0));

    verify(reconciliationService).reconcile("ELECTROCO", SETTLEMENT_DATE, expectedRecords);
  }

  @Test
  void invalidCsvReturnsBadRequest() throws Exception {
    String invalidBody =
        "{\"billerCode\":\"ELECTROCO\",\"settlementDate\":\"2026-12-17\",\"csvContent\":"
            + "\"paymentReference,billerReference,amount,status\\nPAY-1,ELC-1\\n\"}";

    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/run")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalidBody))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("INVALID_SETTLEMENT_FILE"));

    verifyNoInteractions(reconciliationService);
  }

  @Test
  void missingInputReturnsBadRequest() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/run")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"billerCode\":\"  \",\"settlementDate\":\"2026-12-17\",\"csvContent\":\""
                        + CSV.replace("\n", "\\n")
                        + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/run")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_BODY.replace("\"2026-12-17\"", "null")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/run")
                .with(authentication(authenticationFor(Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

    verifyNoInteractions(reconciliationService);
  }

  @Test
  void unauthenticatedRequestReturnsUnauthorized() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/admin/reconciliation/run")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_BODY))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(reconciliationService);
  }

  @Test
  void customerAndAgentAreForbidden() throws Exception {
    for (Role role : List.of(Role.CUSTOMER, Role.AGENT)) {
      mockMvc
          .perform(
              post("/api/v1/admin/reconciliation/run")
                  .with(authentication(authenticationFor(role)))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(VALID_BODY))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }

    verifyNoInteractions(reconciliationService);
  }

  private static Authentication authenticationFor(Role role) {
    return new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(USER_ID, "01012345678", role, null),
        null,
        List.of(new SimpleGrantedAuthority(role.authority())));
  }
}
