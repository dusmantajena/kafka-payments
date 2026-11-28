package com.dj.payment.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Topics are owned and created by the producing service.
 * Spring's KafkaAdmin creates them at startup if they don't exist (broker auto-create is disabled).
 */
@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic paymentInitiatedTopic(@Value("${app.kafka.topics.payment-initiated}") String name,
                                          @Value("${app.kafka.partitions}") int partitions,
                                          @Value("${app.kafka.replicas}") int replicas) {
        return TopicBuilder.name(name)
                .partitions(partitions)           // 3 partitions -> up to 3 consumers in parallel per group
                .replicas(replicas)               // copy on all 3 brokers
                .config(TopicConfig.MIN_IN_SYNC_REPLICAS_CONFIG, "2")      // survive 1 broker loss with acks=all
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(7L * 24 * 60 * 60 * 1000)) // 7 days
                .build();
    }
}
