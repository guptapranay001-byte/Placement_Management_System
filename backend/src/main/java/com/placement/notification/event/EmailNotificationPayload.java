package com.placement.notification.event;

import com.placement.notification.entity.NotificationType;

public record EmailNotificationPayload(
        String recipientEmail,
        String recipientName,
        NotificationType notificationType,
        String title,
        String message,
        String actionUrl,
        String relatedEntityType,
        Long relatedEntityId
) {
}
