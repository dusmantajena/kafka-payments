package com.dj.fraud.stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.stereotype.Component;

@Component
public class TopologyLogger {

    private static final Logger log = LoggerFactory.getLogger(TopologyLogger.class);

    private final StreamsBuilderFactoryBean factoryBean;

    public TopologyLogger(StreamsBuilderFactoryBean factoryBean) {
        this.factoryBean = factoryBean;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logTopology() {
        if (factoryBean.getTopology() != null) {
            log.info("Fraud detection topology:\n{}", factoryBean.getTopology().describe());
        }
    }
}
