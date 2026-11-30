package com.dj.notification.listener;

import com.dj.notification.dto.NotificationUpdate;
import com.dj.notification.entity.Channel;
import com.dj.notification.event.PaymentEvent;
import com.dj.notification.service.LiveFeedService;
import com.dj.notification.service.NotificationService;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
public class EmailNotificationListener {

    private final NotificationService notificationService;
    private final LiveFeedService liveFeedService;

    public EmailNotificationListener(NotificationService notificationService, LiveFeedService liveFeedService) {
        this.notificationService = notificationService;
        this.liveFeedService = liveFeedService;
    }

    @KafkaListener(
            id = "email-listener",
            topics = {"${app.kafka.topics.approved}", "${app.kafka.topics.flagged}"},
            groupId = "${app.kafka.groups.email}",
            concurrency = "3")
    public void onPaymentDecision(@Payload PaymentEvent event,
                                  @Header(name = "correlationId", required = false) String correlationId,
                                  @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                  Acknowledgment ack) {
        MDC.put("correlationId", correlationId);
        try {
            NotificationService.Outcome outcome = notificationService.send(event, Channel.EMAIL);
            liveFeedService.broadcastNotification(NotificationUpdate.of(event, Channel.EMAIL,
                    outcome == NotificationService.Outcome.SENT ? "SENT" : "DUPLICATE_SKIPPED", topic, null));
            ack.acknowledge();
        } finally {
            MDC.remove("correlationId");
        }
    }
}
