package com.dj.notification.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentEvent(
        UUID paymentId,
        String accountId,
        BigDecimal amount,
        String currency,
        String merchant,
        String status,
        Instant occurredAt,
        String fraudReason,
        Long velocityCount
) {
}
