package com.dj.notification.service;

import com.dj.notification.dto.LiveNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Keeps the open browser connections (SSE) and pushes every consumed event to all of them.
 * Best-effort by design: a dead browser tab must never block or fail Kafka consumption.
 */
@Service
public class LiveFeedService {

    private static final Logger log = LoggerFactory.getLogger(LiveFeedService.class);

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L); // no server-side timeout
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(ex -> emitters.remove(emitter));
        send(emitter, SseEmitter.event().name("connected").data("subscribed"));
        log.debug("SSE client connected, total={}", emitters.size());
        return emitter;
    }

    public void broadcast(LiveNotification notification) {
        for (SseEmitter emitter : emitters) {
            send(emitter, SseEmitter.event()
                    .id(notification.paymentId().toString())
                    .name("payment")
                    .data(notification));
        }
    }

    /** Keeps idle connections alive through proxies/load balancers. */
    @Scheduled(fixedRate = 15_000)
    public void heartbeat() {
        for (SseEmitter emitter : emitters) {
            send(emitter, SseEmitter.event().comment("heartbeat"));
        }
    }

    public int clientCount() {
        return emitters.size();
    }

    private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException ex) {
            emitters.remove(emitter);
            log.debug("Dropped SSE client: {}", ex.getMessage());
        }
    }
}
