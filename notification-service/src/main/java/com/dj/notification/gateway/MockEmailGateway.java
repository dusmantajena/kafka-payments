package com.dj.notification.gateway;

import com.dj.notification.entity.Channel;
import com.dj.notification.event.PaymentEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class MockEmailGateway implements NotificationGateway {

    private static final Logger log = LoggerFactory.getLogger(MockEmailGateway.class);

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    @Override
    public void send(PaymentEvent event, String message) {
        log.info("Email sent to {}: {}", event.accountId(), message);
    }
}
