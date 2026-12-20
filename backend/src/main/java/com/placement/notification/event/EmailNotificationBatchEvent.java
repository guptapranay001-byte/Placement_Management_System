package com.placement.notification.event;

import java.util.List;

/**
 * Internal event emitted after saving direct announcements so emails dispatch only after commit.
 */
public record EmailNotificationBatchEvent(List<EmailNotificationPayload> emails) {
}
