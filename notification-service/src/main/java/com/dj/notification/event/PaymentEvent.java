package com.dj.notification.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Consumer-side copy of the payment event contract (JSON).
 * Kept independent from payment-service's class on purpose - no shared jar coupling.
 */
public record PaymentEvent(
        UUID paymentId,
        String accountId,
        BigDecimal amount,
        String currency,
        String merchant,
        String status,
        Instant occurredAt
) {
}
