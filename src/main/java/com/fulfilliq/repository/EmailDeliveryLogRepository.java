package com.fulfilliq.repository;

import com.fulfilliq.entity.EmailDeliveryLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmailDeliveryLogRepository extends JpaRepository<EmailDeliveryLog, Long> {
    List<EmailDeliveryLog> findTop100ByOrderByCreatedAtDesc();
}
