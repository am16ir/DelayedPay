package com.DelayedPay.DelayedPay.shared.interfaces;

import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;

public interface BillerAdapter {
    BillInquiryResult inquire(String billRef);
    BillerPaymentResponse submit(BillerPaymentRequest request);
    BillerPaymentResponse checkStatus(String paymentReference);
    BillerPaymentResponse handleCallback(BillerCallbackPayload callback);
}