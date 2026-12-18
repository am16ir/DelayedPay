package com.DelayedPay.DelayedPay.shared;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.DelayedPay.DelayedPay.billerintegration.controllers.TopUpNetCallbackController;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class OpenApiDocsIntegrationTest {

  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
  private static final List<String> HTTP_METHODS =
      List.of("get", "put", "post", "delete", "patch", "options", "head", "trace");
  private static final Set<String> PUBLIC_OPERATIONS =
      Set.of(
          "POST /api/v1/auth/register",
          "POST /api/v1/auth/login",
          "POST /api/v1/callbacks/topupnet");
  private static final Set<String> ERROR_CODES =
      Set.of("400", "401", "403", "404", "409", "422", "500", "503");
  private static final Map<String, List<String>> REQUIRED_DTO_FIELDS =
      Map.ofEntries(
          Map.entry("ApiErrorResponse", List.of("timestamp", "status", "error", "message", "path")),
          Map.entry(
              "RegisterCustomerRequest",
              List.of("fullName", "mobileNumber", "nationalId", "password")),
          Map.entry("LoginRequest", List.of("identifier", "password")),
          Map.entry(
              "CardTopUpRequest",
              List.of("idempotencyKey", "amount", "cardNumber", "expiryMonthYear", "cvv")),
          Map.entry(
              "AgentCashTopUpRequest",
              List.of("posTerminalAccountId", "customerMobileNumber", "idempotencyKey", "amount")),
          Map.entry(
              "SubmitKycRequest",
              List.of("nationalIdFrontRef", "nationalIdBackRef", "liveSelfieRef")),
          Map.entry("RejectKycRequest", List.of("rejectionReason")),
          Map.entry("ReasonRequest", List.of("reason")),
          Map.entry("BillInquiryRequest", List.of("billerCode", "billRef")),
          Map.entry(
              "RunReconciliationRequest", List.of("billerCode", "settlementDate", "csvContent")),
          Map.entry(
              "CreateBillerRequest", List.of("code", "name", "category", "apiVersion", "feeType")),
          Map.entry("EditBillerRequest", List.of("name", "category", "apiVersion")),
          Map.entry("TopUpNetWebhookRequest", List.of("reference", "status")),
          Map.entry(
              "AuthTokenResponse",
              List.of(
                  "accessToken",
                  "tokenType",
                  "expiresInSeconds",
                  "userId",
                  "identifier",
                  "role",
                  "accountId")),
          Map.entry(
              "CustomerRegistrationResult",
              List.of(
                  "userId",
                  "accountId",
                  "walletId",
                  "fullName",
                  "mobileNumber",
                  "nationalId",
                  "dateOfBirth",
                  "tier",
                  "dailyBillLimit",
                  "createdAt")),
          Map.entry(
              "TopUpResult",
              List.of(
                  "transactionId",
                  "accountId",
                  "channel",
                  "principalAmount",
                  "feeAmount",
                  "totalAmount",
                  "status",
                  "availableBalance",
                  "heldBalance",
                  "createdAt",
                  "idempotentReplay")),
          Map.entry(
              "ReconciliationReport",
              List.of(
                  "billerCode",
                  "settlementDate",
                  "totalPayLinkRecords",
                  "totalSettlementRecords",
                  "matchedCount",
                  "resolvedCompletedCount",
                  "resolvedFailedCount",
                  "discrepancies",
                  "generatedAt")),
          Map.entry(
              "FeeConfig",
              List.of(
                  "fixedFee",
                  "percentageRate",
                  "minPercentageFee",
                  "tierThreshold",
                  "lowTierFee",
                  "highTierFee",
                  "commissionRate")),
          Map.entry(
              "LimitConfig",
              List.of(
                  "minSinglePayment",
                  "maxSinglePayment",
                  "basicDailyLimit",
                  "verifiedDailyLimit",
                  "terminalDailyLimit")),
          Map.entry("VelocityConfig", List.of("maxAttempts", "windowSeconds", "blockMinutes")));

  @Autowired private WebApplicationContext webApplicationContext;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
  }

  @Test
  void apiDocsGeneratesCleanOpenApiSpecForAllControllers() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.openapi").value(startsWith("3.")))
        .andExpect(jsonPath("$.info.title").value("PayLink API"))
        .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
        .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
        .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post.security").doesNotExist())
        .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security").doesNotExist())
        .andExpect(jsonPath("$.paths['/api/v1/kyc'].post.security[0].bearerAuth").exists())
        .andExpect(jsonPath("$.paths['/api/v1/top-ups/card'].post.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/top-ups/agent-cash'].post.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/wallets/me/balance'].get.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/wallets/me/transactions'].get.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/users/{id}/block'].post.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/users/{id}/unblock'].post.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/users/{id}/unblock'].post.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/users/{id}/unblock'].post.responses['200']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/users/{id}/unblock'].post.responses['409']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/kyc/{id}/approve'].post.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/kyc/{id}/approve'].post.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/kyc/{id}/approve'].post.responses['200']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/kyc/{id}/approve'].post.responses['409']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/kyc/{id}/reject'].post.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/kyc/{id}/reject'].post.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/kyc/{id}/reject'].post.responses['200']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/kyc/{id}/reject'].post.responses['409']").exists())
        .andExpect(
            jsonPath(
                    "$.paths['/api/v1/admin/ledger-entries/{id}/reverse'].post.security[0].bearerAuth")
                .exists())
        .andExpect(jsonPath("$.paths['/api/v1/payments'].post.security[0].bearerAuth").exists())
        .andExpect(jsonPath("$.paths['/api/billers'].get.security[0].bearerAuth").exists())
        .andExpect(jsonPath("$.paths['/api/billers/{code}'].get.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/billers/{code}/fields'].get.security[0].bearerAuth").exists())
        .andExpect(jsonPath("$.paths['/api/admin/billers'].post.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/admin/billers'].post.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(jsonPath("$.paths['/api/admin/billers'].post.responses['403']").exists())
        .andExpect(
            jsonPath("$.paths['/api/admin/billers/{code}'].put.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/admin/billers/{code}'].put.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(jsonPath("$.paths['/api/admin/billers/{code}'].put.responses['403']").exists())
        .andExpect(
            jsonPath("$.paths['/api/admin/billers/{code}/disable'].post.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/admin/billers/{code}/disable'].post.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/admin/billers/{code}/disable'].post.responses['403']").exists())
        .andExpect(
            jsonPath("$.paths['/api/admin/billers/{code}/enable'].post.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/admin/billers/{code}/enable'].post.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/admin/billers/{code}/enable'].post.responses['403']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.security").doesNotExist())
        .andExpect(
            jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.description")
                .value(containsString("X-TopUpNet-Webhook-Secret")))
        .andExpect(jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.responses['401']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.responses['400']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.responses['503']").exists())
        .andExpect(
            jsonPath(
                    "$.paths['/api/v1/support/payments/{paymentReference}'].get.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/bill-inquiries'].post.security[0].bearerAuth").exists())
        .andExpect(jsonPath("$.paths['/api/v1/bill-inquiries'].post.responses['503']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/bill-inquiries'].post.responses['422']").doesNotExist())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/fee-config'].get.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/fee-config'].put.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/limit-config'].get.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/limit-config'].put.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/velocity-config'].get.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/velocity-config'].put.security[0].bearerAuth")
                .exists())
        .andExpect(jsonPath("$.paths['/api/admin/billers'].get.security[0].bearerAuth").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/fee-config'].put.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/limit-config'].put.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/velocity-config'].put.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/reconciliation/run'].post.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/reconciliation/run'].post.description")
                .value(containsString("ROLE_ADMIN")))
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/reconciliation/run'].post.responses['200']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/reconciliation/run'].post.responses['400']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/reconciliation/run'].post.responses['401']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/reconciliation/run'].post.responses['403']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/reconciliation/run'].post.responses['503']")
                .doesNotExist());
  }

  @Test
  void allOperationsHaveMetadataSecurityAndErrorSchemas() throws Exception {
    String body =
        mockMvc
            .perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    JsonNode root = OBJECT_MAPPER.readTree(body);

    JsonNode paths = root.path("paths");
    assertTrue(paths.isObject() && !paths.isEmpty(), "OpenAPI paths must be generated");

    int operationCount = 0;
    Iterator<Map.Entry<String, JsonNode>> pathFields = paths.fields();
    while (pathFields.hasNext()) {
      Map.Entry<String, JsonNode> pathEntry = pathFields.next();
      for (String method : HTTP_METHODS) {
        JsonNode operation = pathEntry.getValue().path(method);
        if (operation.isMissingNode()) {
          continue;
        }
        operationCount++;
        String operationKey = method.toUpperCase(Locale.ROOT) + " " + pathEntry.getKey();

        JsonNode tags = operation.path("tags");
        assertTrue(tags.isArray() && !tags.isEmpty(), operationKey + " must have at least one tag");
        assertFalse(
            operation.path("summary").asText().isBlank(), operationKey + " must have a summary");
        assertFalse(
            operation.path("description").asText().isBlank(),
            operationKey + " must have a description");

        JsonNode security = operation.path("security");
        if (PUBLIC_OPERATIONS.contains(operationKey)) {
          assertTrue(
              security.isMissingNode() || (security.isArray() && security.isEmpty()),
              operationKey + " must remain public");
        } else {
          assertTrue(
              security.isArray() && !security.isEmpty(),
              operationKey + " must declare bearer security");
          assertTrue(
              security.get(0).has("bearerAuth"),
              operationKey + " must require bearerAuth security");
        }

        JsonNode responses = operation.path("responses");
        boolean hasErrorResponse = false;
        Iterator<Map.Entry<String, JsonNode>> responseFields = responses.fields();
        while (responseFields.hasNext()) {
          Map.Entry<String, JsonNode> responseEntry = responseFields.next();
          if (!ERROR_CODES.contains(responseEntry.getKey())) {
            continue;
          }
          hasErrorResponse = true;
          JsonNode schema =
              responseEntry.getValue().path("content").path("application/json").path("schema");
          assertEquals(
              "#/components/schemas/ApiErrorResponse",
              schema.path("$ref").asText(),
              operationKey
                  + " response "
                  + responseEntry.getKey()
                  + " must reference ApiErrorResponse");
        }
        assertTrue(hasErrorResponse, operationKey + " must document at least one error response");
      }
    }
    assertEquals(31, operationCount, "every controller operation must be documented");

    JsonNode callbackParameters =
        paths.path("/api/v1/callbacks/topupnet").path("post").path("parameters");
    JsonNode webhookHeader = null;
    for (JsonNode parameter : callbackParameters) {
      if (TopUpNetCallbackController.WEBHOOK_SECRET_HEADER.equals(
          parameter.path("name").asText())) {
        webhookHeader = parameter;
        break;
      }
    }
    assertNotNull(webhookHeader, "TopUpNet callback webhook secret header must be documented");
    assertEquals("header", webhookHeader.path("in").asText());
    assertTrue(webhookHeader.path("required").asBoolean());

    JsonNode schemas = root.path("components").path("schemas");
    for (Map.Entry<String, List<String>> dtoEntry : REQUIRED_DTO_FIELDS.entrySet()) {
      JsonNode schema = schemas.path(dtoEntry.getKey());
      assertFalse(schema.isMissingNode(), "Schema " + dtoEntry.getKey() + " must be registered");
      JsonNode properties = schema.path("properties");
      JsonNode required = schema.path("required");
      for (String field : dtoEntry.getValue()) {
        assertTrue(
            properties.has(field), dtoEntry.getKey() + " schema must document property " + field);
        assertTrue(
            containsText(required, field),
            dtoEntry.getKey() + " schema must mark " + field + " as required");
      }
    }
  }

  private static boolean containsText(JsonNode arrayNode, String value) {
    if (arrayNode == null || !arrayNode.isArray()) {
      return false;
    }
    for (JsonNode node : arrayNode) {
      if (value.equals(node.asText())) {
        return true;
      }
    }
    return false;
  }
}
