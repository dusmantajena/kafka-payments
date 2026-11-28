package com.dj.payment.dto;

import com.dj.payment.entity.Payment;
import com.dj.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        String accountId,
        BigDecimal amount,
        String currency,
        String merchant,
        PaymentStatus status,
        String correlationId,
        Instant createdAt
) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getPaymentId(), p.getAccountId(), p.getAmount(), p.getCurrency(),
                p.getMerchant(), p.getStatus(), p.getCorrelationId(), p.getCreatedAt());
    }
}
