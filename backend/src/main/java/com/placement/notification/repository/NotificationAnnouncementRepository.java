package com.placement.notification.repository;

import com.placement.notification.entity.NotificationAnnouncement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface NotificationAnnouncementRepository extends JpaRepository<NotificationAnnouncement, Long> {

    @Override
    @EntityGraph(attributePaths = {"createdByUser"})
    Page<NotificationAnnouncement> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"createdByUser"})
    Optional<NotificationAnnouncement> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"createdByUser"})
    @Query("""
            select a from NotificationAnnouncement a
            where a.targetRoles = :token
               or a.targetRoles like :prefix
               or a.targetRoles like :suffix
               or a.targetRoles like :middle
            """)
    Page<NotificationAnnouncement> findByTargetRoleToken(
            @Param("token") String token,
            @Param("prefix") String prefix,
            @Param("suffix") String suffix,
            @Param("middle") String middle,
            Pageable pageable
    );
}
