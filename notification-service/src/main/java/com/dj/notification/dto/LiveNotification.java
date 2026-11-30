package com.dj.notification.dto;

import com.dj.notification.event.PaymentEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LiveNotification(
        UUID paymentId,
        String accountId,
        BigDecimal amount,
        String currency,
        String merchant,
        String status,
        String fraudReason,
        Long velocityCount,
        String eventType,
        String correlationId,
        String topic,
        int partition,
        long offset,
        Instant occurredAt,
        Instant receivedAt
) {
    public static LiveNotification of(PaymentEvent e, String eventType, String correlationId,
                                      String topic, int partition, long offset) {
        return new LiveNotification(e.paymentId(), e.accountId(), e.amount(), e.currency(), e.merchant(),
                e.status(), e.fraudReason(), e.velocityCount(), eventType, correlationId,
                topic, partition, offset, e.occurredAt(), Instant.now());
    }
}
