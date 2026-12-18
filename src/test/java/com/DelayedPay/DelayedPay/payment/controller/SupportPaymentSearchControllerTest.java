package com.DelayedPay.DelayedPay.payment.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.accounts.domain.EntryDirection;
import com.DelayedPay.DelayedPay.accounts.domain.HoldStatus;
import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.auth.JwtAuthenticationFilter;
import com.DelayedPay.DelayedPay.auth.JwtTokenProvider;
import com.DelayedPay.DelayedPay.auth.Role;
import com.DelayedPay.DelayedPay.auth.SecurityConfig;
import com.DelayedPay.DelayedPay.payment.domain.InvalidPaymentReferenceException;
import com.DelayedPay.DelayedPay.payment.domain.NotificationChannel;
import com.DelayedPay.DelayedPay.payment.domain.NotificationStatus;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.Header;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.Hold;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.LedgerEntry;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.Notification;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.NotificationAttempt;
import com.DelayedPay.DelayedPay.payment.domain.PaymentHistoryView.TimelineEntry;
import com.DelayedPay.DelayedPay.payment.domain.PaymentInitiator;
import com.DelayedPay.DelayedPay.payment.domain.PaymentNotFoundException;
import com.DelayedPay.DelayedPay.payment.domain.PaymentState;
import com.DelayedPay.DelayedPay.payment.service.PaymentHistoryService;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SupportPaymentSearchController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ClockConfig.class})
class SupportPaymentSearchControllerTest {

  private static final UUID SUPPORT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
  private static final UUID AGENT_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
  private static final UUID TERMINAL_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
  private static final UUID LEDGER_ACCOUNT_ID =
      UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
  private static final String REFERENCE = "PAY-2026-0001";

  @Autowired private MockMvc mockMvc;

  @MockitoBean private PaymentHistoryService paymentHistoryService;

  @MockitoBean private AuditLogger auditLogger;

  @MockitoBean private JwtTokenProvider jwtTokenProvider;

  @Test
  void returnsFullPaymentHistoryForSupportEmployee() throws Exception {
    when(paymentHistoryService.search(REFERENCE, SUPPORT_ID)).thenReturn(sampleView());

    mockMvc
        .perform(
            get("/api/v1/support/payments/{paymentReference}", REFERENCE)
                .with(authentication(authenticationFor(SUPPORT_ID, Role.SUPPORT))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.header.paymentReference").value(REFERENCE))
        .andExpect(jsonPath("$.header.billerName").value("ElectroCo"))
        .andExpect(jsonPath("$.header.billerReference").value("ELC-REF-9"))
        .andExpect(jsonPath("$.header.customerPhoneMasked").value("010****5678"))
        .andExpect(jsonPath("$.header.agentId").value(AGENT_ID.toString()))
        .andExpect(jsonPath("$.header.posTerminalId").value(TERMINAL_ID.toString()))
        .andExpect(jsonPath("$.header.agentCommission").value("12.00"))
        .andExpect(jsonPath("$.hold.status").value("CAPTURED"))
        .andExpect(jsonPath("$.timeline[0].toState").value("FUNDS_HELD"))
        .andExpect(jsonPath("$.ledgerEntries[0].entryId").value(LEDGER_ACCOUNT_ID.toString()))
        .andExpect(jsonPath("$.notifications[0].channel").value("SMS"))
        .andExpect(jsonPath("$.notifications[0].finalStatus").value("DELIVERED"))
        .andExpect(jsonPath("$.notifications[0].attempts[2].attemptNumber").value(3));

    verify(paymentHistoryService).search(REFERENCE, SUPPORT_ID);
  }

  @Test
  void deniesUsersWithoutTheSupportRoleAndAuditLogsTheAttempt() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/support/payments/{paymentReference}", REFERENCE)
                .with(authentication(authenticationFor(SUPPORT_ID, Role.CUSTOMER))))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").value("FORBIDDEN"));

    verifyNoInteractions(paymentHistoryService);

    ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
    verify(auditLogger)
        .record(
            eq(SUPPORT_ID.toString()),
            anyString(),
            eq(PaymentHistoryService.TARGET_ENTITY_TYPE),
            eq(REFERENCE),
            eq(PaymentHistoryService.SEARCH_FORBIDDEN),
            details.capture());
    assertThat(details.getValue()).contains(REFERENCE).contains("CUSTOMER");
  }

  @Test
  void rendersStateTransitionTimestampsInCairoTime() throws Exception {
    when(paymentHistoryService.search(REFERENCE, SUPPORT_ID)).thenReturn(sampleView());

    mockMvc
        .perform(
            get("/api/v1/support/payments/{paymentReference}", REFERENCE)
                .with(authentication(authenticationFor(SUPPORT_ID, Role.SUPPORT))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.timeline[0].occurredAt", containsString("2026-12-16T12:14:30")))
        .andExpect(jsonPath("$.timeline[0].occurredAt", containsString("+02:00")));
  }

  @Test
  void requiresAuthentication() throws Exception {
    mockMvc
        .perform(get("/api/v1/support/payments/{paymentReference}", REFERENCE))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(paymentHistoryService);
  }

  @Test
  void returnsInvalidReferenceErrorWithoutQueryingPayments() throws Exception {
    when(paymentHistoryService.search("PAY@2026", SUPPORT_ID))
        .thenThrow(new InvalidPaymentReferenceException("Invalid payment reference: PAY@2026"));

    mockMvc
        .perform(
            get("/api/v1/support/payments/{paymentReference}", "PAY@2026")
                .with(authentication(authenticationFor(SUPPORT_ID, Role.SUPPORT))))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("INVALID_REFERENCE"))
        .andExpect(jsonPath("$.message").value("Invalid payment reference: PAY@2026"));
  }

  @Test
  void returnsPaymentNotFoundWithTheSearchedReference() throws Exception {
    when(paymentHistoryService.search("PAY-2026-9999", SUPPORT_ID))
        .thenThrow(new PaymentNotFoundException("PAY-2026-9999"));

    mockMvc
        .perform(
            get("/api/v1/support/payments/{paymentReference}", "PAY-2026-9999")
                .with(authentication(authenticationFor(SUPPORT_ID, Role.SUPPORT))))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value("PAYMENT_NOT_FOUND"))
        .andExpect(jsonPath("$.message").value(containsString("PAY-2026-9999")));
  }

  private static Authentication authenticationFor(UUID userId, Role role) {
    return new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(userId, "EMP-SUPPORT-01", role, null),
        null,
        List.of(new SimpleGrantedAuthority(role.authority())));
  }

  private static PaymentHistoryView sampleView() {
    Instant now = Instant.parse("2026-12-16T10:15:30Z");
    return new PaymentHistoryView(
        new Header(
            REFERENCE,
            "ElectroCo",
            new BigDecimal("100.00"),
            new BigDecimal("5.00"),
            new BigDecimal("105.00"),
            PaymentState.COMPLETED,
            now,
            PaymentInitiator.AGENT_TERMINAL,
            now.minusSeconds(3600),
            "010****5678",
            "ELC-REF-9",
            AGENT_ID,
            TERMINAL_ID,
            "12.00"),
        new Hold(
            HoldStatus.CAPTURED,
            new BigDecimal("105.00"),
            now.minusSeconds(60),
            now.minusSeconds(20)),
        List.of(
            new TimelineEntry(
                PaymentState.INITIATED,
                PaymentState.FUNDS_HELD,
                now.minusSeconds(60),
                "AGENT_TERMINAL",
                null),
            new TimelineEntry(
                PaymentState.FUNDS_HELD,
                PaymentState.SENT_TO_BILLER,
                now.minusSeconds(40),
                "SYSTEM",
                null),
            new TimelineEntry(
                PaymentState.SENT_TO_BILLER,
                PaymentState.COMPLETED,
                now.minusSeconds(30),
                "BILLER_CALLBACK",
                null)),
        List.of(
            new LedgerEntry(
                LEDGER_ACCOUNT_ID,
                "BILL_PAYMENT",
                EntryDirection.DEBIT,
                new BigDecimal("100.00"),
                LEDGER_ACCOUNT_ID,
                now.minusSeconds(20))),
        List.of(
            new Notification(
                NotificationChannel.SMS,
                NotificationStatus.DELIVERED,
                List.of(
                    new NotificationAttempt(
                        1, now.minusSeconds(30), NotificationStatus.UNDELIVERED),
                    new NotificationAttempt(
                        2, now.minusSeconds(20), NotificationStatus.UNDELIVERED),
                    new NotificationAttempt(
                        3, now.minusSeconds(10), NotificationStatus.DELIVERED)))));
  }
}
