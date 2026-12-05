package com.parikshahub.notifyservice.notification;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping
    public Notification send(@RequestHeader("Idempotency-Key") String idempotencyKey,
                              @RequestBody SendNotificationRequest request) {
        return notificationService.send(request.getCandidateId(), request.getMessage(), idempotencyKey);
    }
}
