package com.fulfilliq.repository;

import com.fulfilliq.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findTop200ByOrderByCreatedAtDesc();
    List<AuditLog> findTop200ByEntityTypeOrderByCreatedAtDesc(String entityType);
    List<AuditLog> findTop200ByActionOrderByCreatedAtDesc(String action);

    @Query("SELECT a FROM AuditLog a WHERE a.actorUserId = :userId OR (a.entityType = 'USER' AND a.entityId = :userIdStr) ORDER BY a.createdAt DESC")
    List<AuditLog> findUserActivity(@Param("userId") Long userId, @Param("userIdStr") String userIdStr);
}
