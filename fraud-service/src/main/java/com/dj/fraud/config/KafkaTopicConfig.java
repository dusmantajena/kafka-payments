package com.dj.fraud.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    private final int partitions;
    private final int replicas;

    public KafkaTopicConfig(@Value("${app.kafka.partitions}") int partitions,
                            @Value("${app.kafka.replicas}") int replicas) {
        this.partitions = partitions;
        this.replicas = replicas;
    }

    @Bean
    public NewTopic paymentApprovedTopic(TopicNames topics) {
        return outputTopic(topics.approved());
    }

    @Bean
    public NewTopic paymentFlaggedTopic(TopicNames topics) {
        return outputTopic(topics.flagged());
    }

    private NewTopic outputTopic(String name) {
        return TopicBuilder.name(name)
                .partitions(partitions)
                .replicas(replicas)
                .config(TopicConfig.MIN_IN_SYNC_REPLICAS_CONFIG, "2")
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(7L * 24 * 60 * 60 * 1000))
                .build();
    }
}
