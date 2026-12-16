package com.DelayedPay.DelayedPay.billerintegration.controllers;

import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;

public interface AsyncBillerCallbackHandler {

  void onCallbackProcessed(
      String billerCode, BillerCallbackPayload payload, BillerPaymentResponse normalizedResult);
}
