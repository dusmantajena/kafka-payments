package com.dj.fraud.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka.topics")
public record TopicNames(
        String initiated,
        String approved,
        String flagged
) {
}
