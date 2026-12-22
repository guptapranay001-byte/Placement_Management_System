package com.placement.notification.repository;

import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationType;
import jakarta.persistence.Tuple;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long>, JpaSpecificationExecutor<Notification> {

    @Override
    @EntityGraph(attributePaths = {"recipientUser"})
    Page<Notification> findAll(@Nullable Specification<Notification> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"recipientUser", "announcement"})
    Optional<Notification> findDetailedById(Long id);

    long countByRecipientUserIdAndReadFalse(Long recipientUserId);

    boolean existsByRecipientUserIdAndEventKey(Long recipientUserId, String eventKey);

    @Query("""
            select n.recipientUser.id, n.eventKey
            from Notification n
            where n.recipientUser.id in :recipientUserIds
              and n.eventKey in :eventKeys
            """)
    List<Tuple> findExistingRecipientEventKeys(
            @Param("recipientUserIds") Collection<Long> recipientUserIds,
            @Param("eventKeys") Collection<String> eventKeys
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
            set n.read = true,
                n.readAt = :readAt,
                n.updatedAt = :readAt
            where n.recipientUser.id = :recipientUserId
              and n.read = false
            """)
    int markAllAsReadByRecipientUserId(
            @Param("recipientUserId") Long recipientUserId,
            @Param("readAt") LocalDateTime readAt
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from Notification n
            where n.recipientUser.id = :recipientUserId
              and n.read = true
            """)
    int deleteAllReadByRecipientUserId(@Param("recipientUserId") Long recipientUserId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
            set n.title = :title,
                n.message = :message,
                n.notificationType = :notificationType,
                n.actionUrl = :actionUrl,
                n.updatedAt = :updatedAt
            where n.announcement.id = :announcementId
            """)
    int updateAnnouncementNotifications(
            @Param("announcementId") Long announcementId,
            @Param("title") String title,
            @Param("message") String message,
            @Param("notificationType") NotificationType notificationType,
            @Param("actionUrl") String actionUrl,
            @Param("updatedAt") LocalDateTime updatedAt
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Notification n where n.announcement.id = :announcementId")
    int deleteAllByAnnouncementId(@Param("announcementId") Long announcementId);
}
