package com.dj.notification.listener;

import com.dj.notification.dto.LiveNotification;
import com.dj.notification.event.PaymentEvent;
import com.dj.notification.service.LiveFeedService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Phase 1: single consumer group feeding the live dashboard.
 * Phase 2 moves this to payment.approved / payment.flagged; Phase 3 adds sms-group and email-group
 * (fan-out), manual acks, retry topics and a DLT.
 */
@Component
public class PaymentEventListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventListener.class);

    private final LiveFeedService liveFeedService;

    public PaymentEventListener(LiveFeedService liveFeedService) {
        this.liveFeedService = liveFeedService;
    }

    @KafkaListener(
            id = "live-feed-listener",
            topics = "${app.kafka.topics.payment-initiated}",
            groupId = "${app.kafka.groups.live-feed}",
            concurrency = "3")   // one consumer thread per partition
    public void onPaymentEvent(@Payload PaymentEvent event,
                               @Header(name = "correlationId", required = false) String correlationId,
                               @Header(name = "eventType", required = false) String eventType,
                               @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                               @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                               @Header(KafkaHeaders.OFFSET) long offset) {
        MDC.put("correlationId", correlationId);
        try {
            log.info("Received {} paymentId={} account={} amount={} {} from {}-{}@{}",
                    eventType, event.paymentId(), event.accountId(), event.amount(), event.currency(),
                    topic, partition, offset);

            liveFeedService.broadcast(LiveNotification.of(event, eventType, correlationId, topic, partition, offset));
        } finally {
            MDC.remove("correlationId");
        }
    }
}
