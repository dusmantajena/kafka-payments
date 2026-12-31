package com.dj.payment.producer;

import com.dj.payment.event.PaymentEvent;
import com.dj.payment.event.PaymentInitiatedApplicationEvent;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentEventProducerTest {

    private static final String TOPIC = "payment.initiated";

    @Mock
    private KafkaTemplate<String, PaymentEvent> kafkaTemplate;

    @Captor
    private ArgumentCaptor<ProducerRecord<String, PaymentEvent>> sentRecord;

    private PaymentEventProducer producer;

    @BeforeEach
    void setUp() {
        producer = new PaymentEventProducer(kafkaTemplate, TOPIC);
    }

    @Test
    void sendsEventKeyedByAccountWithHeaders() {
        when(kafkaTemplate.send(ArgumentMatchers.<ProducerRecord<String, PaymentEvent>>any()))
                .thenReturn(new CompletableFuture<>());
        PaymentEvent payload = payload();

        producer.onPaymentInitiated(new PaymentInitiatedApplicationEvent(payload, "corr-1"));

        verify(kafkaTemplate).send(sentRecord.capture());
        ProducerRecord<String, PaymentEvent> sent = sentRecord.getValue();
        assertThat(sent.topic()).isEqualTo(TOPIC);
        assertThat(sent.key()).isEqualTo("ACC-1001");
        assertThat(sent.value()).isEqualTo(payload);
        assertThat(header(sent, "correlationId")).isEqualTo("corr-1");
        assertThat(header(sent, "eventType")).isEqualTo(PaymentEvent.TYPE_PAYMENT_INITIATED);
        assertThat(header(sent, "source")).isEqualTo("payment-service");
    }

    @Test
    void failedSendIsNotThrownToTheCaller() {
        when(kafkaTemplate.send(ArgumentMatchers.<ProducerRecord<String, PaymentEvent>>any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        assertThatCode(() -> producer.onPaymentInitiated(new PaymentInitiatedApplicationEvent(payload(), "corr-1")))
                .doesNotThrowAnyException();
    }

    private static String header(ProducerRecord<String, PaymentEvent> sent, String name) {
        return new String(sent.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    private static PaymentEvent payload() {
        return new PaymentEvent(UUID.randomUUID(), "ACC-1001", new BigDecimal("10.00"), "GBP", "Test Merchant",
                "INITIATED", Instant.parse("2026-01-01T10:00:00Z"));
    }
}
