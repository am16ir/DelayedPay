package com.DelayedPay.DelayedPay.shared.dto;

import java.math.BigDecimal;

public record BillInquiryResult(
        String billerCode,
        String billRef,
        BigDecimal dueAmount,
        String billerReference,
        boolean isPayable
) {}