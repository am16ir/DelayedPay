package com.DelayedPay.DelayedPay.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.accounts.domain.LedgerEntry;
import com.DelayedPay.DelayedPay.accounts.repository.LedgerEntryRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class AuthAndRbacIntegrationTest {

  private static final String SEEDED_ADMIN_CODE = "EMP-ADMIN-01";
  private static final String SEEDED_ADMIN_PASSWORD = "AdminPass#2026";
  private static final String SEEDED_AGENT_CODE = "AGT-CAIRO-01";
  private static final String SEEDED_AGENT_PASSWORD = "AgentPass#2026";
  private static final String SEEDED_TERMINAL_ACCOUNT_ID = "33333333-3333-3333-3333-333333333301";

  @Autowired private WebApplicationContext webApplicationContext;

  @Autowired private LedgerEntryRepository ledgerEntryRepository;

  private MockMvc mockMvc;
  private final ObjectMapper objectMapper = new ObjectMapper();

  @BeforeEach
  void setUp() {
    this.mockMvc =
        MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
  }

  @Test
  @DisplayName("Seeded Admin and Agent accounts authenticate and enforce RBAC across all endpoints")
  void shouldAuthenticateSeededRolesAndEnforceRbac() throws Exception {
    // 1. Unauthenticated requests must receive 401
    mockMvc.perform(get("/api/v1/wallets/me/balance")).andExpect(status().isUnauthorized());

    // 2. Invalid credentials must receive 401
    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"identifier\":\""
                        + SEEDED_ADMIN_CODE
                        + "\",\"password\":\"WrongPassword#999\"}"))
        .andExpect(status().isUnauthorized());

    // 3. Login as seeded Admin (EMP-ADMIN-01) and seeded Agent (AGT-CAIRO-01)
    String adminToken = loginAndExtractToken(SEEDED_ADMIN_CODE, SEEDED_ADMIN_PASSWORD);
    String agentToken = loginAndExtractToken(SEEDED_AGENT_CODE, SEEDED_AGENT_PASSWORD);

    // 4. Register & login a new Customer
    String mobile = randomMobileNumber();
    String nationalId = "2980515010" + randomFourDigits();
    MvcResult registerResult =
        mockMvc
            .perform(
                post("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"fullName\":\"Ramy Zaher\",\"mobileNumber\":\""
                            + mobile
                            + "\",\"nationalId\":\""
                            + nationalId
                            + "\",\"password\":\"CustomerPass#2026\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.tier").value("BASIC"))
            .andReturn();

    JsonNode registeredJson =
        objectMapper.readTree(registerResult.getResponse().getContentAsString());
    String customerUserId = registeredJson.get("userId").asText();
    String customerAccountId = registeredJson.get("accountId").asText();
    String customerToken = loginAndExtractToken(mobile, "CustomerPass#2026");

    // 5. Cross-role RBAC checks -> 403 Forbidden
    mockMvc
        .perform(
            get("/api/v1/wallets/me/balance")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            get("/api/v1/wallets/me/balance")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + agentToken))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            post("/api/v1/top-ups/agent-cash")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"posTerminalAccountId\":\""
                        + SEEDED_TERMINAL_ACCOUNT_ID
                        + "\",\"customerMobileNumber\":\""
                        + mobile
                        + "\",\"idempotencyKey\":\"rbac-1\",\"amount\":100.00}"))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            post("/api/v1/admin/users/" + customerUserId + "/block")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Customer attempting admin block\"}"))
        .andExpect(status().isForbidden());

    // 6. Customer card top-up (201), declined card (422), and agent cash top-up (201)
    mockMvc
        .perform(
            post("/api/v1/top-ups/card")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"idempotencyKey\":\"rest-card-1\",\"amount\":250.00,\"cardNumber\":\"4242424242424242\",\"expiryMonthYear\":\"12/29\",\"cvv\":\"123\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.availableBalance").value(250.00));

    mockMvc
        .perform(
            post("/api/v1/top-ups/card")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"idempotencyKey\":\"rest-card-decline\",\"amount\":50.00,\"cardNumber\":\"4242424242420000\",\"expiryMonthYear\":\"12/29\",\"cvv\":\"123\"}"))
        .andExpect(status().is(422));

    mockMvc
        .perform(
            post("/api/v1/top-ups/agent-cash")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"posTerminalAccountId\":\""
                        + SEEDED_TERMINAL_ACCOUNT_ID
                        + "\",\"customerMobileNumber\":\""
                        + mobile
                        + "\",\"idempotencyKey\":\"rest-cash-1\",\"amount\":150.00}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.availableBalance").value(400.00));

    // 7. Customer balance & paginated history
    mockMvc
        .perform(
            get("/api/v1/wallets/me/balance")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.availableBalance").value(400.00));

    mockMvc
        .perform(
            get("/api/v1/wallets/me/transactions?page=0&size=10")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2));

    // 8. Customer KYC submit + Admin approve
    MvcResult kycResult =
        mockMvc
            .perform(
                post("/api/v1/kyc")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"nationalIdFrontRef\":\"front.png\",\"nationalIdBackRef\":\"back.png\",\"liveSelfieRef\":\"selfie.png\"}"))
            .andExpect(status().isCreated())
            .andReturn();
    String kycId =
        objectMapper
            .readTree(kycResult.getResponse().getContentAsString())
            .get("kycRequestId")
            .asText();

    mockMvc
        .perform(
            post("/api/v1/admin/kyc/" + kycId + "/approve")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));

    // 9. Admin ledger reversal (201) + duplicate reversal (409)
    List<LedgerEntry> entries =
        ledgerEntryRepository.findByAccountIdOrderByCreatedAtAsc(
            UUID.fromString(customerAccountId));
    assertThat(entries).hasSize(2);
    UUID secondEntryId = entries.get(1).getEntryId();

    mockMvc
        .perform(
            post("/api/v1/admin/ledger-entries/" + secondEntryId + "/reverse")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Duplicate cash deposit correction\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.reversalOfEntryId").value(secondEntryId.toString()));

    mockMvc
        .perform(
            post("/api/v1/admin/ledger-entries/" + secondEntryId + "/reverse")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Second duplicate reversal attempt\"}"))
        .andExpect(status().isConflict());

    // 10. Admin manual block -> blocked user login returns 403 -> Admin unblock restores login
    mockMvc
        .perform(
            post("/api/v1/admin/users/" + customerUserId + "/block")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Manual compliance freeze during review\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.type").value("MANUAL"));

    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + mobile + "\",\"password\":\"CustomerPass#2026\"}"))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            post("/api/v1/admin/users/" + customerUserId + "/unblock")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Compliance review cleared customer account\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.manuallyBlocked").value(false));

    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + mobile + "\",\"password\":\"CustomerPass#2026\"}"))
        .andExpect(status().isOk());
  }

  private String loginAndExtractToken(String identifier, String password) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"identifier\":\""
                            + identifier
                            + "\",\"password\":\""
                            + password
                            + "\"}"))
            .andExpect(status().isOk())
            .andReturn();
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
    String token = json.get("accessToken").asText();
    assertThat(token).isNotBlank();
    return token;
  }

  private static String randomMobileNumber() {
    return "010" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
  }

  private static String randomFourDigits() {
    return String.format("%04d", ThreadLocalRandom.current().nextInt(10_000));
  }
}
