package com.placement.notification.dto;

import com.placement.notification.entity.NotificationType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class AnnouncementResponse {

    private final Long id;
    private final String title;
    private final String message;
    private final NotificationType notificationType;
    private final String targetRoles;
    private final String actionUrl;
    private final int recipientCount;
    private final Long createdByUserId;
    private final String createdByName;
    private final LocalDateTime createdAt;
}
