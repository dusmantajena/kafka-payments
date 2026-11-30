package com.dj.fraud.config;

import org.apache.kafka.streams.errors.StreamsUncaughtExceptionHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafkaStreams;
import org.springframework.kafka.config.StreamsBuilderFactoryBeanConfigurer;

@Configuration
@EnableKafkaStreams
public class KafkaStreamsConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaStreamsConfig.class);

    @Bean
    public StreamsBuilderFactoryBeanConfigurer streamsLifecycleConfigurer() {
        return factoryBean -> {
            factoryBean.setStateListener((newState, oldState) ->
                    log.info("Kafka Streams state: {} -> {}", oldState, newState));

            factoryBean.setStreamsUncaughtExceptionHandler(ex -> {
                log.error("Stream thread failed, replacing it: {}", ex.getMessage(), ex);
                return StreamsUncaughtExceptionHandler.StreamThreadExceptionResponse.REPLACE_THREAD;
            });
        };
    }
}
