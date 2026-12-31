package com.dj.notification.listener;

import com.dj.notification.dto.NotificationUpdate;
import com.dj.notification.entity.Channel;
import com.dj.notification.event.PaymentEvent;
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
class EmailNotificationListenerTest {

    private static final String TOPIC = "payment.flagged";

    @Mock
    private NotificationService notificationService;

    @Mock
    private LiveFeedService liveFeedService;

    @Mock
    private Acknowledgment ack;

    private final PaymentEvent event = new PaymentEvent(UUID.randomUUID(), "ACC-1001", new BigDecimal("1500.00"),
            "GBP", "Test Merchant", "FLAGGED", Instant.parse("2026-01-01T10:00:00Z"), "HIGH_VALUE", 1L);

    private EmailNotificationListener listener;

    @BeforeEach
    void setUp() {
        listener = new EmailNotificationListener(notificationService, liveFeedService);
    }

    @Test
    void commitsOffsetAfterEmailIsSent() {
        when(notificationService.send(event, Channel.EMAIL)).thenReturn(NotificationService.Outcome.SENT);

        listener.onPaymentDecision(event, "corr-1", TOPIC, ack);

        ArgumentCaptor<NotificationUpdate> update = ArgumentCaptor.forClass(NotificationUpdate.class);
        verify(liveFeedService).broadcastNotification(update.capture());
        assertThat(update.getValue().channel()).isEqualTo(Channel.EMAIL);
        assertThat(update.getValue().status()).isEqualTo("SENT");
        verify(ack).acknowledge();
    }

    @Test
    void doesNotCommitOffsetWhenSendingFails() {
        when(notificationService.send(event, Channel.EMAIL)).thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> listener.onPaymentDecision(event, "corr-1", TOPIC, ack))
                .isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(ack, liveFeedService);
    }
}
