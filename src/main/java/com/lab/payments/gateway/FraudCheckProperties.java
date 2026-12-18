package com.lab.payments.gateway;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "fraud-check")
public record FraudCheckProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {

    public FraudCheckProperties {
        if (baseUrl == null) baseUrl = "http://localhost:9099";
        if (connectTimeout == null) connectTimeout = Duration.ofMillis(500);
        if (readTimeout == null) readTimeout = Duration.ofSeconds(1);
    }
}