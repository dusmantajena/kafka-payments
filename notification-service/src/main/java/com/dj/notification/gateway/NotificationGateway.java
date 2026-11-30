package com.dj.notification.gateway;

import com.dj.notification.entity.Channel;
import com.dj.notification.event.PaymentEvent;

public interface NotificationGateway {

    Channel channel();

    void send(PaymentEvent event, String message);
}
