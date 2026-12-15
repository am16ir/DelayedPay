package com.DelayedPay.DelayedPay.billerintegration.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "paylink.billers")
public record BillerClientProperties(
    long timeoutMs,
    EndpointProperties electroco,
    EndpointProperties aquaco,
    TopUpNetProperties topupnet) {

  public record EndpointProperties(String baseUrl) {}

  public record TopUpNetProperties(String baseUrl, String callbackUrl) {}
}
