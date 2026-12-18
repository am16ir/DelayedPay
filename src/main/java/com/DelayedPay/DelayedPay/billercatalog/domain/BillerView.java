package com.DelayedPay.DelayedPay.billercatalog.domain;

import java.util.List;

public record BillerView(
    String code,
    String name,
    String category,
    String apiVersion,
    boolean active,
    boolean promoActive,
    List<BillerInputField> inputFields) {}
