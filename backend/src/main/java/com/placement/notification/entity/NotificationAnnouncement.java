package com.placement.notification.entity;

import com.placement.auth.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Audit record for administrative broadcast announcements sent across roles or targeted user sets.
 */
@Entity
@Table(
        name = "notification_announcements",
        indexes = {
                @Index(name = "idx_notif_announcements_created_by", columnList = "created_by_user_id"),
                @Index(name = "idx_notif_announcements_created_at", columnList = "created_at"),
                @Index(name = "idx_notif_announcements_type", columnList = "notification_type")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class NotificationAnnouncement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_user_id", nullable = false)
    private User createdByUser;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "message", nullable = false, columnDefinition = "TEXT")
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 50)
    private NotificationType notificationType;

    @Column(name = "target_roles", length = 120)
    private String targetRoles;

    @Column(name = "action_url", length = 500)
    private String actionUrl;

    @Column(name = "recipient_count", nullable = false)
    private int recipientCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
