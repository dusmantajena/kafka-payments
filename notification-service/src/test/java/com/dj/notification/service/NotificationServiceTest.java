package com.dj.notification.service;

import com.dj.notification.entity.Channel;
import com.dj.notification.entity.NotificationLog;
import com.dj.notification.entity.NotificationStatus;
import com.dj.notification.event.PaymentEvent;
import com.dj.notification.exception.GatewayException;
import com.dj.notification.gateway.NotificationGateway;
import com.dj.notification.repository.NotificationLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final UUID PAYMENT_ID = UUID.fromString("5b1d0c7e-8f2a-4c1b-9e6d-2a7f4b8c9d10");

    @Mock
    private NotificationLogRepository repository;

    @Mock
    private NotificationGateway smsGateway;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        when(smsGateway.channel()).thenReturn(Channel.SMS);
        service = new NotificationService(repository, List.of(smsGateway));
    }

    @Test
    void sendsNotificationAndMarksItSent() {
        givenNoLog();
        givenLogIsSavedBeforeSending();
        PaymentEvent event = approved();

        assertThat(service.send(event, Channel.SMS)).isEqualTo(NotificationService.Outcome.SENT);

        verify(smsGateway).send(event, "DJ Bank: GBP 25.50 paid to Test Merchant from ACC-1001.");
        assertThat(savedBeforeSending().getStatus()).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    void flaggedPaymentMessageGivesTheReason() {
        givenNoLog();
        givenLogIsSavedBeforeSending();
        PaymentEvent event = event("FLAGGED", "VELOCITY");

        service.send(event, Channel.SMS);

        verify(smsGateway).send(event, "DJ Bank: a payment of GBP 25.50 to Test Merchant on ACC-1001"
                + " is on hold (VELOCITY). Call us if this wasn't you.");
    }

    @Test
    void skipsNotificationThatWasAlreadySent() {
        NotificationLog sent = log();
        sent.markSent();
        givenLog(sent);

        assertThat(service.send(approved(), Channel.SMS)).isEqualTo(NotificationService.Outcome.DUPLICATE);

        verify(smsGateway, never()).send(any(), anyString());
        verify(repository, never()).saveAndFlush(any(NotificationLog.class));
    }

    @Test
    void sendsAgainWhenTheEarlierAttemptFailed() {
        NotificationLog failed = log();
        failed.markFailed("SMS provider timeout");
        givenLog(failed);
        givenLogIsSavedBeforeSending();

        assertThat(service.send(approved(), Channel.SMS)).isEqualTo(NotificationService.Outcome.SENT);

        assertThat(failed.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(failed.getFailureReason()).isNull();
    }

    @Test
    void gatewayFailureIsThrownAndNotMarkedSent() {
        givenNoLog();
        givenLogIsSavedBeforeSending();
        doThrow(new GatewayException("SMS provider timeout")).when(smsGateway).send(any(), anyString());

        assertThatThrownBy(() -> service.send(approved(), Channel.SMS)).isInstanceOf(GatewayException.class);

        assertThat(savedBeforeSending().getStatus()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void recordsFailureAfterRetriesAreExhausted() {
        givenNoLog();

        service.recordFailure(approved(), Channel.SMS, "SMS provider unavailable");

        ArgumentCaptor<NotificationLog> saved = ArgumentCaptor.forClass(NotificationLog.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getPaymentId()).isEqualTo(PAYMENT_ID);
        assertThat(saved.getValue().getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(saved.getValue().getFailureReason()).isEqualTo("SMS provider unavailable");
    }

    @Test
    void failureNeverReplacesASentNotification() {
        NotificationLog sent = log();
        sent.markSent();
        givenLog(sent);

        service.recordFailure(approved(), Channel.SMS, "late failure");

        assertThat(sent.getStatus()).isEqualTo(NotificationStatus.SENT);
        verify(repository, never()).save(any(NotificationLog.class));
    }

    @Test
    void historyIsFilteredByAccountWhenGiven() {
        NotificationLog accountLog = log();
        NotificationLog otherLog = log();
        when(repository.findTop50ByAccountIdOrderByUpdatedAtDesc(eq("ACC-1001"))).thenReturn(List.of(accountLog));
        when(repository.findTop50ByOrderByUpdatedAtDesc()).thenReturn(List.of(accountLog, otherLog));

        assertThat(service.history("ACC-1001")).containsExactly(accountLog);
        assertThat(service.history(null)).containsExactly(accountLog, otherLog);
        assertThat(service.history(" ")).containsExactly(accountLog, otherLog);
    }

    private void givenNoLog() {
        when(repository.findByPaymentIdAndChannel(PAYMENT_ID, Channel.SMS)).thenReturn(Optional.empty());
    }

    private void givenLog(NotificationLog log) {
        when(repository.findByPaymentIdAndChannel(PAYMENT_ID, Channel.SMS)).thenReturn(Optional.of(log));
    }

    private void givenLogIsSavedBeforeSending() {
        when(repository.saveAndFlush(any(NotificationLog.class))).thenAnswer(call -> call.getArgument(0));
    }

    private NotificationLog savedBeforeSending() {
        ArgumentCaptor<NotificationLog> saved = ArgumentCaptor.forClass(NotificationLog.class);
        verify(repository).saveAndFlush(saved.capture());
        return saved.getValue();
    }

    private static NotificationLog log() {
        return new NotificationLog(PAYMENT_ID, "ACC-1001", new BigDecimal("25.50"), "GBP",
                Channel.SMS, "APPROVED", "Test message");
    }

    private static PaymentEvent approved() {
        return event("APPROVED", null);
    }

    private static PaymentEvent event(String status, String fraudReason) {
        return new PaymentEvent(PAYMENT_ID, "ACC-1001", new BigDecimal("25.5"), "GBP", "Test Merchant",
                status, Instant.parse("2026-01-01T10:00:00Z"), fraudReason, 1L);
    }
}
