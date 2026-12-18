package com.DelayedPay.DelayedPay.billercatalog.domain;

public record Biller(
    String code, String name, String category, String apiVersion, boolean active) {}
