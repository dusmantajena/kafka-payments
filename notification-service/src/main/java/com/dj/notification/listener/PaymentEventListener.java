package com.dj.notification.listener;

import com.dj.notification.dto.LiveNotification;
import com.dj.notification.event.PaymentEvent;
import com.dj.notification.service.LiveFeedService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventListener {

    static final String TYPE_APPROVED = "PAYMENT_APPROVED";
    static final String TYPE_FLAGGED = "PAYMENT_FLAGGED";

    private static final Logger log = LoggerFactory.getLogger(PaymentEventListener.class);

    private final LiveFeedService liveFeedService;

    public PaymentEventListener(LiveFeedService liveFeedService) {
        this.liveFeedService = liveFeedService;
    }

    @KafkaListener(
            id = "live-feed-listener",
            topics = {"${app.kafka.topics.approved}", "${app.kafka.topics.flagged}"},
            groupId = "${app.kafka.groups.live-feed}",
            concurrency = "3")
    public void onPaymentDecision(@Payload PaymentEvent event,
                                  @Header(name = "correlationId", required = false) String correlationId,
                                  @Header(name = "eventType", required = false) String eventType,
                                  @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                  @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                                  @Header(KafkaHeaders.OFFSET) long offset,
                                  Acknowledgment ack) {
        MDC.put("correlationId", correlationId);
        try {
            switch (eventType == null ? "" : eventType) {
                case TYPE_APPROVED -> log.info("APPROVED paymentId={} account={} amount={} {} from {}-{}@{}",
                        event.paymentId(), event.accountId(), event.amount(), event.currency(), topic, partition, offset);
                case TYPE_FLAGGED -> log.warn("FRAUD ALERT paymentId={} account={} amount={} {} reason={} count={} from {}-{}@{}",
                        event.paymentId(), event.accountId(), event.amount(), event.currency(),
                        event.fraudReason(), event.velocityCount(), topic, partition, offset);
                default -> log.warn("Unknown eventType '{}' for paymentId={} from {}-{}@{}",
                        eventType, event.paymentId(), topic, partition, offset);
            }

            liveFeedService.broadcast(LiveNotification.of(event, eventType, correlationId, topic, partition, offset));
            ack.acknowledge();
        } finally {
            MDC.remove("correlationId");
        }
    }
}
