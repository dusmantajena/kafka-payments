package com.dj.fraud.service;

import com.dj.fraud.config.FraudProperties;
import com.dj.fraud.event.PaymentEvent;
import com.dj.fraud.event.VelocityWindow;
import org.springframework.stereotype.Service;

@Service
public class FraudRuleService {

    public static final String REASON_HIGH_VALUE = "HIGH_VALUE";
    public static final String REASON_VELOCITY = "VELOCITY";

    private final FraudProperties properties;

    public FraudRuleService(FraudProperties properties) {
        this.properties = properties;
    }

    public PaymentEvent evaluate(VelocityWindow window) {
        PaymentEvent payment = window.lastPayment();

        if (payment.amount().compareTo(properties.highValueThreshold()) >= 0) {
            return payment.withDecision(PaymentEvent.STATUS_FLAGGED, REASON_HIGH_VALUE, window.count());
        }
        if (window.count() > properties.velocityMaxPayments()) {
            return payment.withDecision(PaymentEvent.STATUS_FLAGGED, REASON_VELOCITY, window.count());
        }
        return payment.withDecision(PaymentEvent.STATUS_APPROVED, null, window.count());
    }
}
