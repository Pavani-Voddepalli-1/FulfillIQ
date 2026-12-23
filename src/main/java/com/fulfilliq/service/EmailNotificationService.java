package com.fulfilliq.service;

import com.fulfilliq.entity.EmailDeliveryLog;
import com.fulfilliq.repository.EmailDeliveryLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Sends real SMTP emails when SMTP_ENABLED=true and SMTP_HOST is configured.
 * When SMTP is not configured, logs PENDING_CONFIGURATION truthfully in email_delivery_logs
 * and never pretends an email was sent.
 */
@Service
public class EmailNotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final EmailDeliveryLogRepository emailLogRepository;
    private final boolean smtpEnabled;
    private final String smtpHost;
    private final String fromAddress;

    public EmailNotificationService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            EmailDeliveryLogRepository emailLogRepository,
            @Value("${fulfilliq.mail.enabled:false}") boolean smtpEnabled,
            @Value("${fulfilliq.mail.host:}") String smtpHost,
            @Value("${fulfilliq.mail.from:no-reply@fulfilliq.local}") String fromAddress) {
        this.mailSenderProvider = mailSenderProvider;
        this.emailLogRepository = emailLogRepository;
        this.smtpEnabled = smtpEnabled;
        this.smtpHost = smtpHost != null ? smtpHost.trim() : "";
        this.fromAddress = fromAddress;
    }

    public boolean isConfigured() {
        return smtpEnabled && !smtpHost.isEmpty() && mailSenderProvider.getIfAvailable() != null;
    }

    @Transactional
    public EmailDeliveryLog send(String recipient, String subject, String body, String templateType) {
        if (!isConfigured()) {
            return emailLogRepository.save(new EmailDeliveryLog(
                    recipient, subject, templateType, "PENDING_CONFIGURATION",
                    "SMTP is not configured (set SMTP_ENABLED=true and SMTP_HOST/credentials to enable live delivery)."
            ));
        }
        try {
            JavaMailSender sender = mailSenderProvider.getIfAvailable();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(recipient);
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);

            return emailLogRepository.save(new EmailDeliveryLog(
                    recipient, subject, templateType, "SENT", "Delivered via configured SMTP relay."
            ));
        } catch (Exception ex) {
            log.warn("SMTP email delivery failed for template {}: {}", templateType, ex.getMessage());
            return emailLogRepository.save(new EmailDeliveryLog(
                    recipient, subject, templateType, "FAILED",
                    ex.getMessage() != null && ex.getMessage().length() > 380
                            ? ex.getMessage().substring(0, 380)
                            : String.valueOf(ex.getMessage())
            ));
        }
    }

    @Transactional(readOnly = true)
    public List<EmailDeliveryLog> recentLogs() {
        return emailLogRepository.findTop100ByOrderByCreatedAtDesc();
    }
}
