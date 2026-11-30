package com.dj.notification.listener;

import com.dj.notification.dto.NotificationUpdate;
import com.dj.notification.entity.Channel;
import com.dj.notification.event.PaymentEvent;
import com.dj.notification.exception.GatewayException;
import com.dj.notification.service.LiveFeedService;
import com.dj.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
public class SmsNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(SmsNotificationListener.class);

    private final NotificationService notificationService;
    private final LiveFeedService liveFeedService;

    public SmsNotificationListener(NotificationService notificationService, LiveFeedService liveFeedService) {
        this.notificationService = notificationService;
        this.liveFeedService = liveFeedService;
    }

    @RetryableTopic(
            attempts = "4",
            numPartitions = "3",
            replicationFactor = "3",
            backOff = @BackOff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
            retryTopicSuffix = "-sms-retry",
            dltTopicSuffix = "-sms-dlt")
    @KafkaListener(
            id = "sms-listener",
            topics = {"${app.kafka.topics.approved}", "${app.kafka.topics.flagged}"},
            groupId = "${app.kafka.groups.sms}",
            concurrency = "3")
    public void onPaymentDecision(@Payload PaymentEvent event,
                                  @Header(name = "correlationId", required = false) String correlationId,
                                  @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                  Acknowledgment ack) {
        MDC.put("correlationId", correlationId);
        try {
            NotificationService.Outcome outcome = notificationService.send(event, Channel.SMS);
            liveFeedService.broadcastNotification(NotificationUpdate.of(event, Channel.SMS,
                    outcome == NotificationService.Outcome.SENT ? "SENT" : "DUPLICATE_SKIPPED", topic, null));
            ack.acknowledge();
        } catch (GatewayException ex) {
            log.warn("SMS for payment {} failed on {}: {} - will retry", event.paymentId(), topic, ex.getMessage());
            liveFeedService.broadcastNotification(NotificationUpdate.of(event, Channel.SMS, "RETRYING", topic, ex.getMessage()));
            throw ex;
        } finally {
            MDC.remove("correlationId");
        }
    }

    @DltHandler
    public void onDeadLetter(@Payload PaymentEvent event,
                             @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                             @Header(name = KafkaHeaders.EXCEPTION_MESSAGE, required = false) String exceptionMessage,
                             Acknowledgment ack) {
        String error = failureReason(exceptionMessage);
        log.error("SMS for payment {} moved to {} after all retries: {}", event.paymentId(), topic, error);
        notificationService.recordFailure(event, Channel.SMS, error);
        liveFeedService.broadcastNotification(NotificationUpdate.of(event, Channel.SMS, "FAILED", topic, error));
        ack.acknowledge();
    }

    private static String failureReason(String message) {
        if (message == null || message.isBlank()) {
            return "Retries exhausted";
        }
        int lastCause = message.lastIndexOf("; ");
        return lastCause >= 0 ? message.substring(lastCause + 2) : message;
    }
}
