package com.dj.notification.service;

import com.dj.notification.entity.Channel;
import com.dj.notification.entity.NotificationLog;
import com.dj.notification.event.PaymentEvent;
import com.dj.notification.gateway.NotificationGateway;
import com.dj.notification.repository.NotificationLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class NotificationService {

    public enum Outcome { SENT, DUPLICATE }

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationLogRepository repository;
    private final Map<Channel, NotificationGateway> gateways = new EnumMap<>(Channel.class);

    public NotificationService(NotificationLogRepository repository, List<NotificationGateway> gateways) {
        this.repository = repository;
        gateways.forEach(g -> this.gateways.put(g.channel(), g));
    }

    @Transactional
    public Outcome send(PaymentEvent event, Channel channel) {
        Optional<NotificationLog> existing = repository.findByPaymentIdAndChannel(event.paymentId(), channel);
        if (existing.filter(NotificationLog::isSent).isPresent()) {
            log.info("Duplicate {} skipped for payment {}", channel, event.paymentId());
            return Outcome.DUPLICATE;
        }

        String message = compose(event);
        NotificationLog entry = existing.orElseGet(() -> new NotificationLog(event.paymentId(), event.accountId(),
                event.amount(), event.currency(), channel, event.status(), message));
        entry.markPending();
        NotificationLog saved = repository.saveAndFlush(entry);

        gateways.get(channel).send(event, message);

        saved.markSent();
        return Outcome.SENT;
    }

    @Transactional
    public void recordFailure(PaymentEvent event, Channel channel, String reason) {
        NotificationLog entry = repository.findByPaymentIdAndChannel(event.paymentId(), channel)
                .orElseGet(() -> new NotificationLog(event.paymentId(), event.accountId(),
                        event.amount(), event.currency(), channel, event.status(), compose(event)));
        if (entry.isSent()) {
            return;
        }
        entry.markFailed(reason);
        repository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<NotificationLog> history(String accountId) {
        return accountId == null || accountId.isBlank()
                ? repository.findTop50ByOrderByUpdatedAtDesc()
                : repository.findTop50ByAccountIdOrderByUpdatedAtDesc(accountId);
    }

    private String compose(PaymentEvent event) {
        String amount = event.currency() + " " + event.amount().setScale(2, RoundingMode.HALF_UP).toPlainString();
        if ("FLAGGED".equals(event.status())) {
            return "DJ Bank: a payment of " + amount + " to " + event.merchant() + " on " + event.accountId()
                    + " is on hold (" + event.fraudReason() + "). Call us if this wasn't you.";
        }
        return "DJ Bank: " + amount + " paid to " + event.merchant() + " from " + event.accountId() + ".";
    }
}
