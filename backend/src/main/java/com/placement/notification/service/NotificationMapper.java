package com.placement.notification.service;

import com.placement.auth.entity.User;
import com.placement.notification.dto.AdminNotificationResponse;
import com.placement.notification.dto.AnnouncementResponse;
import com.placement.notification.dto.NotificationResponse;
import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationAnnouncement;
import org.springframework.stereotype.Component;

/**
 * Maps notification and announcement entities to API responses while keeping internal fields private.
 */
@Component
public class NotificationMapper {

    public NotificationResponse toUserResponse(Notification notification) {
        NotificationAnnouncement announcement = notification.getAnnouncement();
        return NotificationResponse.builder()
                .id(notification.getId())
                .title(notification.getTitle())
                .message(notification.getMessage())
                .notificationType(notification.getNotificationType())
                .relatedEntityType(notification.getRelatedEntityType())
                .relatedEntityId(notification.getRelatedEntityId())
                .actionUrl(notification.getActionUrl())
                .announcementId(announcement != null ? announcement.getId() : null)
                .isRead(notification.isRead())
                .readAt(notification.getReadAt())
                .createdAt(notification.getCreatedAt())
                .updatedAt(notification.getUpdatedAt())
                .build();
    }

    public AdminNotificationResponse toAdminResponse(Notification notification) {
        User recipient = notification.getRecipientUser();
        NotificationAnnouncement announcement = notification.getAnnouncement();
        return AdminNotificationResponse.builder()
                .id(notification.getId())
                .recipientUserId(recipient.getId())
                .recipientName(recipient.getFullName())
                .recipientEmail(recipient.getEmail())
                .recipientRole(recipient.getRole())
                .title(notification.getTitle())
                .message(notification.getMessage())
                .notificationType(notification.getNotificationType())
                .relatedEntityType(notification.getRelatedEntityType())
                .relatedEntityId(notification.getRelatedEntityId())
                .actionUrl(notification.getActionUrl())
                .announcementId(announcement != null ? announcement.getId() : null)
                .isRead(notification.isRead())
                .readAt(notification.getReadAt())
                .createdAt(notification.getCreatedAt())
                .updatedAt(notification.getUpdatedAt())
                .build();
    }

    public AnnouncementResponse toAnnouncementResponse(NotificationAnnouncement announcement) {
        User creator = announcement.getCreatedByUser();
        return AnnouncementResponse.builder()
                .id(announcement.getId())
                .title(announcement.getTitle())
                .message(announcement.getMessage())
                .notificationType(announcement.getNotificationType())
                .targetRoles(announcement.getTargetRoles())
                .actionUrl(announcement.getActionUrl())
                .recipientCount(announcement.getRecipientCount())
                .createdByUserId(creator.getId())
                .createdByName(creator.getFullName())
                .createdAt(announcement.getCreatedAt())
                .build();
    }
}
