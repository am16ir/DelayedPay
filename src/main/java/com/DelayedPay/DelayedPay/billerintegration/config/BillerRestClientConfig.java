package com.DelayedPay.DelayedPay.billerintegration.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(BillerClientProperties.class)
public class BillerRestClientConfig {

  @Bean
  public RestClient billerRestClient(BillerClientProperties properties) {
    Duration timeout = Duration.ofMillis(properties.timeoutMs());

    HttpClient httpClient =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(timeout)
            .build();

    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(timeout);

    return RestClient.builder().requestFactory(requestFactory).build();
  }
}
