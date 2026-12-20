package com.placement.notification.entity;

import com.placement.auth.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Per-recipient notification entry supporting read/unread tracking, navigation links,
 * and idempotent per-recipient event keys.
 */
@Entity
@Table(
        name = "notifications",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_notifications_recipient_event_key",
                        columnNames = {"recipient_user_id", "event_key"}
                )
        },
        indexes = {
                @Index(name = "idx_notifications_recipient_user", columnList = "recipient_user_id"),
                @Index(name = "idx_notifications_is_read", columnList = "is_read"),
                @Index(name = "idx_notifications_created_at", columnList = "created_at"),
                @Index(name = "idx_notifications_type", columnList = "notification_type"),
                @Index(name = "idx_notifications_recipient_read_created", columnList = "recipient_user_id, is_read, created_at"),
                @Index(name = "idx_notifications_announcement", columnList = "announcement_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_user_id", nullable = false)
    private User recipientUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "announcement_id")
    private NotificationAnnouncement announcement;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "message", nullable = false, columnDefinition = "TEXT")
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 50)
    private NotificationType notificationType;

    @Column(name = "related_entity_type", length = 60)
    private String relatedEntityType;

    @Column(name = "related_entity_id")
    private Long relatedEntityId;

    @Column(name = "action_url", length = 500)
    private String actionUrl;

    @Column(name = "event_key", length = 160)
    private String eventKey;

    @Column(name = "is_read", nullable = false)
    private boolean read = false;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = createdAt != null ? createdAt : LocalDateTime.now();
        createdAt = now;
        updatedAt = updatedAt != null ? updatedAt : now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /**
     * Marks this notification as read idempotently; returns true only on the first transition.
     */
    public boolean markAsRead(LocalDateTime timestamp) {
        if (this.read) {
            return false;
        }
        this.read = true;
        this.readAt = timestamp;
        this.updatedAt = timestamp;
        return true;
    }
}
