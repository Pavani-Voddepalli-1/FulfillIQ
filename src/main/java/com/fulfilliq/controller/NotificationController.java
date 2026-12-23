package com.fulfilliq.controller;

import com.fulfilliq.entity.EmailDeliveryLog;
import com.fulfilliq.entity.Notification;
import com.fulfilliq.security.UserPrincipal;
import com.fulfilliq.service.EmailNotificationService;
import com.fulfilliq.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final EmailNotificationService emailNotificationService;

    public NotificationController(NotificationService notificationService,
                                  EmailNotificationService emailNotificationService) {
        this.notificationService = notificationService;
        this.emailNotificationService = emailNotificationService;
    }

    @GetMapping
    public ResponseEntity<List<Notification>> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(notificationService.listForUser(principal));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Notification> markRead(@PathVariable Long id,
                                                 @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(notificationService.markRead(id, principal));
    }

    @PostMapping("/read-all")
    public ResponseEntity<Map<String, Integer>> markAllRead(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(Map.of("updated", notificationService.markAllRead(principal)));
    }

    @GetMapping("/email-status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER')")
    public ResponseEntity<Map<String, Object>> emailStatus() {
        List<EmailDeliveryLog> logs = emailNotificationService.recentLogs();
        return ResponseEntity.ok(Map.of(
                "smtpConfigured", emailNotificationService.isConfigured(),
                "recentLogs", logs
        ));
    }
}
