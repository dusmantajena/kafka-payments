package com.dj.notification.gateway;

import com.dj.notification.entity.Channel;
import com.dj.notification.event.PaymentEvent;
import com.dj.notification.exception.GatewayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

@Component
public class MockSmsGateway implements NotificationGateway {

    private static final Logger log = LoggerFactory.getLogger(MockSmsGateway.class);

    private final double transientFailureRate;
    private final String alwaysFailMerchant;

    public MockSmsGateway(@Value("${app.notification.sms.transient-failure-rate}") double transientFailureRate,
                          @Value("${app.notification.sms.always-fail-merchant}") String alwaysFailMerchant) {
        this.transientFailureRate = transientFailureRate;
        this.alwaysFailMerchant = alwaysFailMerchant;
    }

    @Override
    public Channel channel() {
        return Channel.SMS;
    }

    @Override
    public void send(PaymentEvent event, String message) {
        if (event.merchant() != null && event.merchant().toUpperCase().contains(alwaysFailMerchant)) {
            throw new GatewayException("SMS provider unavailable");
        }
        if (ThreadLocalRandom.current().nextDouble() < transientFailureRate) {
            throw new GatewayException("SMS provider timeout");
        }
        log.info("SMS sent to {}: {}", event.accountId(), message);
    }
}
