package com.dj.payment.event;

import com.dj.payment.entity.Payment;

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
        Instant occurredAt
) {
    public static final String TYPE_PAYMENT_INITIATED = "PAYMENT_INITIATED";

    public static PaymentEvent initiated(Payment p) {
        return new PaymentEvent(p.getPaymentId(), p.getAccountId(), p.getAmount(), p.getCurrency(),
                p.getMerchant(), p.getStatus().name(), p.getCreatedAt());
    }
}
