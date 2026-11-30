package com.dj.notification.dto;

import com.dj.notification.entity.Channel;
import com.dj.notification.entity.NotificationLog;
import com.dj.notification.event.PaymentEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record NotificationUpdate(
        UUID paymentId,
        String accountId,
        BigDecimal amount,
        String currency,
        Channel channel,
        String status,
        String topic,
        String detail,
        Instant at
) {
    public static NotificationUpdate of(PaymentEvent e, Channel channel, String status, String topic, String detail) {
        return new NotificationUpdate(e.paymentId(), e.accountId(), e.amount(), e.currency(),
                channel, status, topic, detail, Instant.now());
    }

    public static NotificationUpdate from(NotificationLog log) {
        return new NotificationUpdate(log.getPaymentId(), log.getAccountId(), log.getAmount(), log.getCurrency(),
                log.getChannel(), log.getStatus().name(), null,
                log.getFailureReason() != null ? log.getFailureReason() : log.getMessage(), log.getUpdatedAt());
    }
}
