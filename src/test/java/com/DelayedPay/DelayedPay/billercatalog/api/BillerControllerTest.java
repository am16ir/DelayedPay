package com.DelayedPay.DelayedPay.billercatalog.api;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.audit.service.AuditLogger;
import com.DelayedPay.DelayedPay.auth.AuthenticatedPrincipal;
import com.DelayedPay.DelayedPay.auth.JwtAuthenticationFilter;
import com.DelayedPay.DelayedPay.auth.JwtTokenProvider;
import com.DelayedPay.DelayedPay.auth.Role;
import com.DelayedPay.DelayedPay.auth.SecurityConfig;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerCatalog;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerInputField;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerView;
import com.DelayedPay.DelayedPay.shared.ClockConfig;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BillerController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ClockConfig.class})
class BillerControllerTest {

  private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

  @Autowired private MockMvc mockMvc;

  @MockitoBean private BillerCatalog catalog;
  @MockitoBean private AuditLogger auditLogger;
  @MockitoBean private JwtTokenProvider jwtTokenProvider;

  @Test
  void listReturnsInputSchemaAndPromoBadgeForActiveBillers() throws Exception {
    when(catalog.getActiveBillerCatalog()).thenReturn(List.of(sampleView()));

    mockMvc
        .perform(get("/api/billers").with(authentication(authenticationFor(Role.CUSTOMER))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].code").value("ELECTROCO"))
        .andExpect(jsonPath("$[0].name").value("ElectroCo"))
        .andExpect(jsonPath("$[0].category").value("ELECTRICITY"))
        .andExpect(jsonPath("$[0].apiVersion").value("v1"))
        .andExpect(jsonPath("$[0].active").value(true))
        .andExpect(jsonPath("$[0].promoActive").value(true))
        .andExpect(jsonPath("$[0].inputFields[0].key").value("meterNumber"))
        .andExpect(jsonPath("$[0].inputFields[0].label").value("Meter number"))
        .andExpect(jsonPath("$[0].inputFields[0].dataType").value("NUMBER"))
        .andExpect(jsonPath("$[0].inputFields[0].pattern").value("^[0-9]{6,12}$"))
        .andExpect(jsonPath("$[0].inputFields[0].minLength").value(6))
        .andExpect(jsonPath("$[0].inputFields[0].maxLength").value(12))
        .andExpect(jsonPath("$[0].inputFields[0].required").value(true));
  }

  @Test
  void detailReturnsInputSchemaAndPromoBadge() throws Exception {
    when(catalog.getBillerView("ELECTROCO")).thenReturn(sampleView());

    mockMvc
        .perform(get("/api/billers/electroco").with(authentication(authenticationFor(Role.AGENT))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("ELECTROCO"))
        .andExpect(jsonPath("$.promoActive").value(true))
        .andExpect(jsonPath("$.inputFields[0].key").value("meterNumber"));
  }

  @Test
  void unknownBillerReturnsNotFound() throws Exception {
    when(catalog.getBillerView("NOPE")).thenThrow(new BillerNotFoundException("NOPE"));

    mockMvc
        .perform(get("/api/billers/nope").with(authentication(authenticationFor(Role.CUSTOMER))))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.error").value("BILLER_NOT_FOUND"))
        .andExpect(jsonPath("$.path").value("/api/billers/nope"));
  }

  @Test
  void disabledBillerReturnsConflict() throws Exception {
    when(catalog.getBillerView("AQUACO")).thenThrow(new BillerDisabledException("AQUACO"));

    mockMvc
        .perform(get("/api/billers/AQUACO").with(authentication(authenticationFor(Role.CUSTOMER))))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.error").value("BILLER_DISABLED"))
        .andExpect(jsonPath("$.path").value("/api/billers/AQUACO"));
  }

  @Test
  void unauthenticatedRequestIsRejected() throws Exception {
    mockMvc.perform(get("/api/billers")).andExpect(status().isUnauthorized());
    verifyNoInteractions(catalog);
  }

  private static BillerView sampleView() {
    return new BillerView(
        "ELECTROCO",
        "ElectroCo",
        "ELECTRICITY",
        "v1",
        true,
        true,
        List.of(
            new BillerInputField(
                "meterNumber", "Meter number", "NUMBER", "^[0-9]{6,12}$", 6, 12, true)));
  }

  private static Authentication authenticationFor(Role role) {
    return new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(USER_ID, "01012345678", role, null),
        null,
        List.of(new SimpleGrantedAuthority(role.authority())));
  }
}
