package com.dj.fraud.event;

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
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_FLAGGED = "FLAGGED";

    public static final String TYPE_APPROVED = "PAYMENT_APPROVED";
    public static final String TYPE_FLAGGED = "PAYMENT_FLAGGED";

    public PaymentEvent withDecision(String newStatus, String reason, long countInWindow) {
        return new PaymentEvent(paymentId, accountId, amount, currency, merchant,
                newStatus, occurredAt, reason, countInWindow);
    }

    public boolean isFlagged() {
        return STATUS_FLAGGED.equals(status);
    }
}
