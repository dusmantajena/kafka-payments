package com.dj.notification.controller;

import com.dj.notification.service.LiveFeedService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/notifications")
public class NotificationStreamController {

    private final LiveFeedService liveFeedService;

    public NotificationStreamController(LiveFeedService liveFeedService) {
        this.liveFeedService = liveFeedService;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return liveFeedService.subscribe();
    }

    @GetMapping("/clients")
    public Map<String, Integer> clients() {
        return Map.of("connectedClients", liveFeedService.clientCount());
    }
}
