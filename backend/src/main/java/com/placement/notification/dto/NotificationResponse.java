package com.placement.notification.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.placement.notification.entity.NotificationType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class NotificationResponse {

    private final Long id;
    private final String title;
    private final String message;
    private final NotificationType notificationType;
    private final String relatedEntityType;
    private final Long relatedEntityId;
    private final String actionUrl;
    private final Long announcementId;

    @JsonProperty("isRead")
    private final boolean isRead;

    private final LocalDateTime readAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
}
