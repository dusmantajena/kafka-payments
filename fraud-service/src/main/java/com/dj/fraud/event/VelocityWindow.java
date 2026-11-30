package com.dj.fraud.event;

import java.math.BigDecimal;

public record VelocityWindow(
        long count,
        BigDecimal totalAmount,
        PaymentEvent lastPayment
) {
    public static VelocityWindow empty() {
        return new VelocityWindow(0, BigDecimal.ZERO, null);
    }

    public VelocityWindow add(PaymentEvent payment) {
        return new VelocityWindow(count + 1, totalAmount.add(payment.amount()), payment);
    }
}
