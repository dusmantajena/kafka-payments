package com.dj.fraud.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.Duration;

@ConfigurationProperties(prefix = "app.fraud")
public record FraudProperties(
        Duration velocityWindow,
        int velocityMaxPayments,
        BigDecimal highValueThreshold
) {
}
