package com.dj.payment.event;

public record PaymentInitiatedApplicationEvent(PaymentEvent payload, String correlationId) {
}
