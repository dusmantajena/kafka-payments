package com.dj.payment.producer;

import com.dj.payment.event.PaymentEvent;
import com.dj.payment.event.PaymentInitiatedApplicationEvent;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.nio.charset.StandardCharsets;

@Component
public class PaymentEventProducer {

    public static final String HEADER_CORRELATION_ID = "correlationId";
    public static final String HEADER_EVENT_TYPE = "eventType";
    public static final String HEADER_SOURCE = "source";

    private static final Logger log = LoggerFactory.getLogger(PaymentEventProducer.class);

    private final KafkaTemplate<String, PaymentEvent> kafkaTemplate;
    private final String topic;

    public PaymentEventProducer(KafkaTemplate<String, PaymentEvent> kafkaTemplate,
                                @Value("${app.kafka.topics.payment-initiated}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    /**
     * Fires only after the DB transaction commits.
     * Known gap (discussed in interviews): if the app dies between commit and send, the event is lost.
     * Phase 3 tightens this with Kafka transactions; the full fix is the transactional outbox / CDC.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPaymentInitiated(PaymentInitiatedApplicationEvent event) {
        publish(event.payload(), PaymentEvent.TYPE_PAYMENT_INITIATED, event.correlationId());
    }

    private void publish(PaymentEvent payload, String eventType, String correlationId) {
        // Key = accountId -> same account always lands on the same partition -> per-account ordering
        ProducerRecord<String, PaymentEvent> record = new ProducerRecord<>(topic, payload.accountId(), payload);
        record.headers()
                .add(new RecordHeader(HEADER_CORRELATION_ID, correlationId.getBytes(StandardCharsets.UTF_8)))
                .add(new RecordHeader(HEADER_EVENT_TYPE, eventType.getBytes(StandardCharsets.UTF_8)))
                .add(new RecordHeader(HEADER_SOURCE, "payment-service".getBytes(StandardCharsets.UTF_8)));

        // Async send - the HTTP thread is not blocked waiting for broker acks
        kafkaTemplate.send(record).whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("[{}] FAILED to publish {} paymentId={}: {}",
                        correlationId, eventType, payload.paymentId(), ex.getMessage(), ex);
                return;
            }
            var meta = result.getRecordMetadata();
            log.info("[{}] Published {} paymentId={} key={} -> {}-{}@{}",
                    correlationId, eventType, payload.paymentId(), payload.accountId(),
                    meta.topic(), meta.partition(), meta.offset());
        });
    }
}
