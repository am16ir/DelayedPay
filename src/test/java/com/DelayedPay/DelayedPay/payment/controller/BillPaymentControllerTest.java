package com.DelayedPay.DelayedPay.payment.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import com.DelayedPay.DelayedPay.billercatalog.domain.BillerDisabledException;
import com.DelayedPay.DelayedPay.billercatalog.domain.BillerNotFoundException;
import com.DelayedPay.DelayedPay.payment.service.BillPaymentSubmissionService;
import com.DelayedPay.DelayedPay.shared.ApiErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class BillPaymentControllerTest {

  private final BillPaymentController controller =
      new BillPaymentController(mock(BillPaymentSubmissionService.class));

  @Test
  void mapsUnknownBillerTo404() {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/payments");

    ResponseEntity<ApiErrorResponse> response =
        controller.handleBillerNotFound(new BillerNotFoundException("NOPE"), request);

    assertEquals(404, response.getStatusCode().value());
    ApiErrorResponse body = response.getBody();
    assertEquals("BILLER_NOT_FOUND", body.error());
    assertEquals("Unknown biller: NOPE", body.message());
    assertEquals("/api/v1/payments", body.path());
  }

  @Test
  void mapsDisabledBillerTo409() {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/payments");

    ResponseEntity<ApiErrorResponse> response =
        controller.handleBillerDisabled(new BillerDisabledException("AQUACO"), request);

    assertEquals(409, response.getStatusCode().value());
    ApiErrorResponse body = response.getBody();
    assertEquals("BILLER_DISABLED", body.error());
    assertEquals("Biller is disabled: AQUACO", body.message());
    assertEquals("/api/v1/payments", body.path());
  }
}
