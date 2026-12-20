package com.placement.notification.service;

import com.placement.config.NotificationProperties;
import com.placement.notification.event.EmailNotificationPayload;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Optional asynchronous email dispatcher that cleanly skips when email delivery is disabled
 * or unconfigured and isolates SMTP failures from domain transactions.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EmailNotificationService {

    private final NotificationProperties notificationProperties;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final NotificationEmailTemplateBuilder templateBuilder;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Async("notificationTaskExecutor")
    public CompletableFuture<Integer> sendNotificationEmailsAsync(List<EmailNotificationPayload> payloads) {
        int sent = sendNotificationEmails(payloads);
        return CompletableFuture.completedFuture(sent);
    }

    public int sendNotificationEmails(List<EmailNotificationPayload> payloads) {
        if (payloads == null || payloads.isEmpty()) {
            return 0;
        }
        if (!notificationProperties.getEmail().isEnabled()) {
            return 0;
        }
        if (!StringUtils.hasText(mailHost)) {
            log.debug("Notification emails enabled, but spring.mail.host is empty; skipping {} email(s).", payloads.size());
            return 0;
        }
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("Notification emails enabled, but JavaMailSender bean is unavailable; skipping {} email(s).", payloads.size());
            return 0;
        }

        int sentCount = 0;
        for (EmailNotificationPayload payload : payloads) {
            if (!StringUtils.hasText(payload.recipientEmail())) {
                continue;
            }
            try {
                MimeMessage message = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
                String fromAddress = notificationProperties.getEmail().getFromAddress();
                String fromName = notificationProperties.getEmail().getFromName();
                if (StringUtils.hasText(fromName)) {
                    helper.setFrom(new InternetAddress(fromAddress, fromName, StandardCharsets.UTF_8.name()));
                } else {
                    helper.setFrom(fromAddress);
                }
                helper.setTo(payload.recipientEmail());
                helper.setSubject(templateBuilder.buildSubject(payload));
                helper.setText(templateBuilder.buildHtmlBody(payload), true);
                mailSender.send(message);
                sentCount++;
            } catch (Exception ex) {
                log.warn(
                        "Failed to deliver email notification type={} to {}: {}",
                        payload.notificationType(),
                        payload.recipientEmail(),
                        ex.getMessage()
                );
            }
        }
        return sentCount;
    }
}
