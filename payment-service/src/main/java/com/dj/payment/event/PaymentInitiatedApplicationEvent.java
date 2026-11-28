package com.dj.payment.event;

/**
 * In-process Spring event raised inside the DB transaction.
 * The Kafka producer listens with AFTER_COMMIT so we never publish a payment that was rolled back.
 */
public record PaymentInitiatedApplicationEvent(PaymentEvent payload, String correlationId) {
}
