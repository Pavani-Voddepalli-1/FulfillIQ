package com.fulfilliq.repository;

import com.fulfilliq.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("SELECT n FROM Notification n WHERE n.recipientUserId = :userId OR n.targetRole = :role OR (n.recipientUserId IS NULL AND n.targetRole = 'ALL') ORDER BY n.createdAt DESC")
    List<Notification> findForUserAndRole(@Param("userId") Long userId, @Param("role") String role);
}
