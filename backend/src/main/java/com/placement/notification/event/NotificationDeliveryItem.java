package com.placement.notification.event;

import com.placement.notification.entity.NotificationType;

public record NotificationDeliveryItem(
        Long recipientUserId,
        String recipientEmail,
        String recipientName,
        NotificationType notificationType,
        String title,
        String message,
        String relatedEntityType,
        Long relatedEntityId,
        String actionUrl,
        String eventKey
) {
}
