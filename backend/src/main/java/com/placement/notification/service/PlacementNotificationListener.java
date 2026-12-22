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
import java.util.Locale;

/**
 * Transaction-aware listener that converts committed domain events into persistent notifications
 * and dispatches optional emails only after DB transactions commit.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PlacementNotificationListener {

    private static final int MAX_RECORD_ATTEMPTS = 3;
    private static final String NOTIFICATION_IDEMPOTENCY_CONSTRAINT = "uk_notifications_recipient_event_key";

    private final NotificationService notificationService;
    private final EmailNotificationService emailNotificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePlacementEvent(PlacementNotificationEvent event) {
        for (int attempt = 1; attempt <= MAX_RECORD_ATTEMPTS; attempt++) {
            try {
                List<EmailNotificationPayload> emails = notificationService.recordEventNotifications(event);
                if (!emails.isEmpty()) {
                    emailNotificationService.sendNotificationEmailsAsync(emails);
                }
                return;
            } catch (DataIntegrityViolationException ex) {
                if (!isNotificationIdempotencyCollision(ex)) {
                    log.warn("Failed to record notification due to data integrity error: {}", ex.getMessage(), ex);
                    return;
                }
                if (attempt == MAX_RECORD_ATTEMPTS) {
                    log.info("Duplicate notification suppressed on commit after {} attempts: {}",
                            attempt, ex.getMessage());
                    return;
                }
                log.debug("Retrying notification recording after concurrent duplicate constraint (attempt {}/{})",
                        attempt, MAX_RECORD_ATTEMPTS);
            } catch (Exception ex) {
                log.warn("Failed to record notification for committed domain event: {}", ex.getMessage(), ex);
                return;
            }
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

    private static boolean isNotificationIdempotencyCollision(DataIntegrityViolationException ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            String message = cursor.getMessage();
            if (message != null) {
                String lower = message.toLowerCase(Locale.ROOT);
                if (lower.contains(NOTIFICATION_IDEMPOTENCY_CONSTRAINT)
                        || (lower.contains("recipient_user_id") && lower.contains("event_key"))) {
                    return true;
                }
            }
            cursor = cursor.getCause();
        }
        return false;
    }
}
