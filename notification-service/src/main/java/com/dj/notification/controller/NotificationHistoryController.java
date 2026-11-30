package com.dj.notification.controller;

import com.dj.notification.dto.NotificationUpdate;
import com.dj.notification.service.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/notifications")
public class NotificationHistoryController {

    private final NotificationService notificationService;

    public NotificationHistoryController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<NotificationUpdate> history(@RequestParam(required = false) String accountId) {
        return notificationService.history(accountId).stream()
                .map(NotificationUpdate::from)
                .toList();
    }
}
