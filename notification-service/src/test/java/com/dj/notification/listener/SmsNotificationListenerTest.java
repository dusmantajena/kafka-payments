package com.dj.notification.listener;

import com.dj.notification.dto.NotificationUpdate;
import com.dj.notification.entity.Channel;
import com.dj.notification.event.PaymentEvent;
import com.dj.notification.exception.GatewayException;
import com.dj.notification.service.LiveFeedService;
import com.dj.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SmsNotificationListenerTest {

    private static final String TOPIC = "payment.approved";
    private static final String DEAD_LETTER_TOPIC = "payment.approved-sms-dlt";

    @Mock
    private NotificationService notificationService;

    @Mock
    private LiveFeedService liveFeedService;

    @Mock
    private Acknowledgment ack;

    private final PaymentEvent event = new PaymentEvent(UUID.randomUUID(), "ACC-1001", new BigDecimal("25.50"),
            "GBP", "Test Merchant", "APPROVED", Instant.parse("2026-01-01T10:00:00Z"), null, 1L);

    private SmsNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new SmsNotificationListener(notificationService, liveFeedService);
    }

    @Test
    void commitsOffsetAfterSmsIsSent() {
        when(notificationService.send(event, Channel.SMS)).thenReturn(NotificationService.Outcome.SENT);

        listener.onPaymentDecision(event, "corr-1", TOPIC, ack);

        assertThat(broadcast().status()).isEqualTo("SENT");
        verify(ack).acknowledge();
    }

    @Test
    void commitsOffsetWhenDuplicateIsSkipped() {
        when(notificationService.send(event, Channel.SMS)).thenReturn(NotificationService.Outcome.DUPLICATE);

        listener.onPaymentDecision(event, "corr-1", TOPIC, ack);

        assertThat(broadcast().status()).isEqualTo("DUPLICATE_SKIPPED");
        verify(ack).acknowledge();
    }

    @Test
    void gatewayFailureIsRethrownForRetryWithoutCommittingOffset() {
        when(notificationService.send(event, Channel.SMS)).thenThrow(new GatewayException("SMS provider timeout"));

        assertThatThrownBy(() -> listener.onPaymentDecision(event, "corr-1", TOPIC, ack))
                .isInstanceOf(GatewayException.class);

        NotificationUpdate update = broadcast();
        assertThat(update.status()).isEqualTo("RETRYING");
        assertThat(update.detail()).isEqualTo("SMS provider timeout");
        verifyNoInteractions(ack);
    }

    @Test
    void deadLetterIsRecordedWithTheRootCause() {
        listener.onDeadLetter(event, DEAD_LETTER_TOPIC, "Listener failed; SMS provider unavailable", ack);

        verify(notificationService).recordFailure(event, Channel.SMS, "SMS provider unavailable");
        assertThat(broadcast().status()).isEqualTo("FAILED");
        verify(ack).acknowledge();
    }

    @Test
    void deadLetterWithoutAnErrorMessageUsesADefaultReason() {
        listener.onDeadLetter(event, DEAD_LETTER_TOPIC, null, ack);

        verify(notificationService).recordFailure(event, Channel.SMS, "Retries exhausted");
    }

    private NotificationUpdate broadcast() {
        ArgumentCaptor<NotificationUpdate> update = ArgumentCaptor.forClass(NotificationUpdate.class);
        verify(liveFeedService).broadcastNotification(update.capture());
        return update.getValue();
    }
}
