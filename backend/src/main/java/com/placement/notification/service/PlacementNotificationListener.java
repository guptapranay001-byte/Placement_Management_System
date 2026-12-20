package com.placement.notification.service;

import com.placement.notification.event.EmailNotificationBatchEvent;
import com.placement.notification.event.EmailNotificationPayload;
import com.placement.notification.event.PlacementNotificationEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * Transaction-aware listener that converts committed domain events into persistent notifications
 * and dispatches optional emails only after DB transactions commit.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PlacementNotificationListener {

    private final NotificationService notificationService;
    private final EmailNotificationService emailNotificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePlacementEvent(PlacementNotificationEvent event) {
        try {
            List<EmailNotificationPayload> emails = notificationService.recordEventNotifications(event);
            if (!emails.isEmpty()) {
                emailNotificationService.sendNotificationEmailsAsync(emails);
            }
        } catch (DataIntegrityViolationException ex) {
            log.info("Duplicate notification suppressed on commit: {}", ex.getMessage());
        } catch (Exception ex) {
            log.warn("Failed to record notification for committed domain event: {}", ex.getMessage(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleAnnouncementEmailBatch(EmailNotificationBatchEvent event) {
        try {
            if (event != null && event.emails() != null && !event.emails().isEmpty()) {
                emailNotificationService.sendNotificationEmailsAsync(event.emails());
            }
        } catch (Exception ex) {
            log.warn("Failed to dispatch announcement email batch: {}", ex.getMessage(), ex);
        }
    }
}
