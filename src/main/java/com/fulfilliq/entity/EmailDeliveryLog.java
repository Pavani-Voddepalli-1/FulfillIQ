package com.fulfilliq.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "email_delivery_logs", indexes = {
        @Index(name = "idx_email_log_status", columnList = "status"),
        @Index(name = "idx_email_log_created", columnList = "created_at")
})
public class EmailDeliveryLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recipient_email", nullable = false, length = 150)
    private String recipientEmail;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(name = "template_type", nullable = false, length = 60)
    private String templateType;

    @Column(nullable = false, length = 32)
    private String status; // SENT | PENDING_CONFIGURATION | FAILED

    @Column(length = 400)
    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public EmailDeliveryLog() {}

    public EmailDeliveryLog(String recipientEmail, String subject, String templateType, String status, String detail) {
        this.recipientEmail = recipientEmail;
        this.subject = subject;
        this.templateType = templateType;
        this.status = status;
        this.detail = detail;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getRecipientEmail() { return recipientEmail; }
    public String getSubject() { return subject; }
    public String getTemplateType() { return templateType; }
    public String getStatus() { return status; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
