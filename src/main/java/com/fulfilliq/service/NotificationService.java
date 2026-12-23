package com.fulfilliq.service;

import com.fulfilliq.entity.Notification;
import com.fulfilliq.entity.NotificationType;
import com.fulfilliq.entity.Role;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.NotificationRepository;
import com.fulfilliq.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void notifyRole(Role role, NotificationType type, String title, String message,
                           String referenceType, Object referenceId) {
        notificationRepository.save(new Notification(
                null,
                role.name(),
                type,
                title,
                message.length() > 500 ? message.substring(0, 497) + "..." : message,
                referenceType,
                referenceId != null ? String.valueOf(referenceId) : null
        ));
    }

    @Transactional
    public void notifyUser(Long userId, NotificationType type, String title, String message,
                           String referenceType, Object referenceId) {
        notificationRepository.save(new Notification(
                userId,
                null,
                type,
                title,
                message.length() > 500 ? message.substring(0, 497) + "..." : message,
                referenceType,
                referenceId != null ? String.valueOf(referenceId) : null
        ));
    }

    @Transactional(readOnly = true)
    public List<Notification> listForUser(UserPrincipal user) {
        return notificationRepository.findForUserAndRole(user.getId(), user.getRole().name());
    }

    @Transactional
    public Notification markRead(Long id, UserPrincipal user) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + id));
        boolean allowed = (notification.getRecipientUserId() != null && notification.getRecipientUserId().equals(user.getId()))
                || user.getRole().name().equals(notification.getTargetRole())
                || "ALL".equals(notification.getTargetRole());
        if (!allowed) {
            throw new org.springframework.security.access.AccessDeniedException("You cannot modify this notification.");
        }
        notification.setRead(true);
        return notificationRepository.save(notification);
    }

    @Transactional
    public int markAllRead(UserPrincipal user) {
        List<Notification> items = listForUser(user);
        int count = 0;
        for (Notification n : items) {
            if (!n.isRead()) {
                n.setRead(true);
                count++;
            }
        }
        notificationRepository.saveAll(items);
        return count;
    }
}
