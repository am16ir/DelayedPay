package com.DelayedPay.DelayedPay.shared;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
            jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.parameters[0].name")
                .value("X-TopUpNet-Webhook-Secret"))
        .andExpect(
            jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.parameters[0].in").value("header"))
        .andExpect(
            jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.parameters[0].required")
                .value(true))
        .andExpect(
            jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.description")
                .value(containsString("X-TopUpNet-Webhook-Secret")))
        .andExpect(jsonPath("$.paths['/api/v1/callbacks/topupnet'].post.responses['401']").exists())
        .andExpect(
            jsonPath(
                    "$.paths['/api/v1/support/payments/{paymentReference}'].get.security[0].bearerAuth")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/bill-inquiries'].post.security[0].bearerAuth").exists())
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
            jsonPath("$.paths['/api/v1/admin/reconciliation/run'].post.responses['503']").exists());
  }
}
