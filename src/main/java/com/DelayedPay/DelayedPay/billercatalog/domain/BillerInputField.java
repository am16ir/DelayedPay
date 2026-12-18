package com.DelayedPay.DelayedPay.billercatalog.domain;

public record BillerInputField(
        String key,
        String label,
        String dataType,
        String pattern,
        Integer minLength,
        Integer maxLength,
        boolean required) {}