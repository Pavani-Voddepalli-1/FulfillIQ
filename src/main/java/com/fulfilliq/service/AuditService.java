package com.fulfilliq.service;

import com.fulfilliq.entity.AuditLog;
import com.fulfilliq.repository.AuditLogRepository;
import com.fulfilliq.security.AccessGuard;
import com.fulfilliq.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final AccessGuard accessGuard;

    public AuditService(AuditLogRepository auditLogRepository, AccessGuard accessGuard) {
        this.auditLogRepository = auditLogRepository;
        this.accessGuard = accessGuard;
    }

    @Transactional
    public void record(String action, String entityType, Object entityId, String summary) {
        Optional<UserPrincipal> actor = accessGuard.currentUserOptional();
        AuditLog entry = new AuditLog(
                actor.map(UserPrincipal::getId).orElse(null),
                actor.map(UserPrincipal::getEmail).orElse("system"),
                actor.map(u -> u.getRole().name()).orElse("SYSTEM"),
                action,
                entityType,
                entityId != null ? String.valueOf(entityId) : null,
                summary.length() > 500 ? summary.substring(0, 497) + "..." : summary
        );
        auditLogRepository.save(entry);
    }

    @Transactional
    public void recordWithActor(Long userId, String email, String role,
                                String action, String entityType, Object entityId, String summary) {
        AuditLog entry = new AuditLog(
                userId, email, role, action, entityType,
                entityId != null ? String.valueOf(entityId) : null,
                summary.length() > 500 ? summary.substring(0, 497) + "..." : summary
        );
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> listRecent(String entityType, String action) {
        if (entityType != null && !entityType.isBlank()) {
            return auditLogRepository.findTop200ByEntityTypeOrderByCreatedAtDesc(entityType.trim());
        }
        if (action != null && !action.isBlank()) {
            return auditLogRepository.findTop200ByActionOrderByCreatedAtDesc(action.trim());
        }
        return auditLogRepository.findTop200ByOrderByCreatedAtDesc();
    }
}
