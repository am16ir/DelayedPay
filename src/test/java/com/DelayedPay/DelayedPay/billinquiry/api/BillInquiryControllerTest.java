package com.DelayedPay.DelayedPay.billinquiry.api;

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
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.BillNotFoundException;
import com.DelayedPay.DelayedPay.billinquiry.application.BillInquiryService;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillInquiryQuote;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillNotPayableException;
import com.DelayedPay.DelayedPay.billinquiry.domain.BillerUnavailableException;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import com.DelayedPay.DelayedPay.shared.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.time.Instant;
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

@WebMvcTest(BillInquiryController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ClockConfig.class})
class BillInquiryControllerTest {

  private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID INQUIRY_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

  @Autowired private MockMvc mockMvc;

  @MockitoBean private BillInquiryService billInquiryService;
  @MockitoBean private AuditLogger auditLogger;
  @MockitoBean private JwtTokenProvider jwtTokenProvider;

  @Test
  void customerReceivesCreatedQuoteWithCairoTimestamps() throws Exception {
    when(billInquiryService.inquire(
            eq(USER_ID), eq("ELECTROCO"), eq("100123"), eq(new BigDecimal("250.00"))))
        .thenReturn(sampleQuote());

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"100123\",\"amount\":250.00}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.inquiryId").value(INQUIRY_ID.toString()))
        .andExpect(jsonPath("$.billerCode").value("ELECTROCO"))
        .andExpect(jsonPath("$.billerName").value("ElectroCo"))
        .andExpect(jsonPath("$.principalAmount").value(250.00))
        .andExpect(jsonPath("$.serviceFee").value(2.50))
        .andExpect(jsonPath("$.totalAmount").value(252.50))
        .andExpect(jsonPath("$.promoApplied").value(false))
        .andExpect(jsonPath("$.createdAt").value("2026-12-18T12:00:00+02:00"))
        .andExpect(jsonPath("$.expiresAt").value("2026-12-18T12:15:00+02:00"));
  }

  @Test
  void agentIsAllowed() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("ELECTROCO"), eq("100123"), eq(null)))
        .thenReturn(sampleQuote());

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.AGENT)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"100123\"}"))
        .andExpect(status().isCreated());
  }

  @Test
  void unauthenticatedRequestIsRejected() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"100123\"}"))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(billInquiryService);
  }

  @Test
  void nonCustomerOrAgentRoleIsForbidden() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.ADMIN)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"100123\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").value("FORBIDDEN"));

    verifyNoInteractions(billInquiryService);
  }

  @Test
  void mapsBillNotFoundTo404() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("ELECTROCO"), eq("999999"), eq(null)))
        .thenThrow(new BillNotFoundException("ELECTROCO", "999999", "bill not found"));

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"999999\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("BILL_NOT_FOUND"))
        .andExpect(jsonPath("$.path").value("/api/v1/bill-inquiries"));
  }

  @Test
  void mapsUnknownBillerTo404() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("NOPE"), eq("100123"), eq(null)))
        .thenThrow(new BillerNotFoundException("NOPE"));

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"NOPE\",\"billRef\":\"100123\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("BILLER_NOT_FOUND"));
  }

  @Test
  void mapsDisabledBillerTo409() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("AQUACO"), eq("100123"), eq(null)))
        .thenThrow(new BillerDisabledException("AQUACO"));

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"AQUACO\",\"billRef\":\"100123\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("BILLER_DISABLED"));
  }

  @Test
  void mapsNotPayableBillTo409() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("ELECTROCO"), eq("100123"), eq(null)))
        .thenThrow(new BillNotPayableException("ELECTROCO", "100123"));

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"100123\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("BILL_NOT_PAYABLE"));
  }

  @Test
  void mapsValidationErrorTo400() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("ELECTROCO"), eq("abc"), eq(null)))
        .thenThrow(new IllegalArgumentException("billRef does not match the required format"));

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"abc\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
  }

  @Test
  void mapsBillerUnavailableTo503() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("ELECTROCO"), eq("100123"), eq(null)))
        .thenThrow(new BillerUnavailableException("ELECTROCO", null));

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"100123\"}"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.status").value(503))
        .andExpect(jsonPath("$.error").value("BILLER_UNAVAILABLE"))
        .andExpect(jsonPath("$.path").value("/api/v1/bill-inquiries"));
  }

  @Test
  void mapsBlockedAccountTo403() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("ELECTROCO"), eq("100123"), eq(null)))
        .thenThrow(new UnauthorizedOperationException("Customer account is blocked"));

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"100123\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").value("FORBIDDEN"));
  }

  @Test
  void verifiesServiceIsCalled() throws Exception {
    when(billInquiryService.inquire(eq(USER_ID), eq("ELECTROCO"), eq("100123"), eq(null)))
        .thenReturn(sampleQuote());

    mockMvc
        .perform(
            post("/api/v1/bill-inquiries")
                .with(authentication(authenticationFor(USER_ID, Role.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"billerCode\":\"ELECTROCO\",\"billRef\":\"100123\"}"))
        .andExpect(status().isCreated());

    verify(billInquiryService).inquire(USER_ID, "ELECTROCO", "100123", null);
  }

  private static BillInquiryQuote sampleQuote() {
    return new BillInquiryQuote(
        INQUIRY_ID,
        USER_ID,
        "ELECTROCO",
        "ElectroCo",
        "100123",
        "MTR-1",
        new BigDecimal("250.00"),
        new BigDecimal("2.50"),
        new BigDecimal("252.50"),
        false,
        Instant.parse("2026-12-18T10:00:00Z"),
        Instant.parse("2026-12-18T10:15:00Z"));
  }

  private static Authentication authenticationFor(UUID userId, Role role) {
    return new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(userId, "01012345678", role, null),
        null,
        List.of(new SimpleGrantedAuthority(role.authority())));
  }
}
