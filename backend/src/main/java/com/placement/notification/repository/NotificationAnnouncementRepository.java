package com.placement.notification.repository;

import com.placement.notification.entity.NotificationAnnouncement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationAnnouncementRepository extends JpaRepository<NotificationAnnouncement, Long> {

    @Override
    @EntityGraph(attributePaths = {"createdByUser"})
    Page<NotificationAnnouncement> findAll(Pageable pageable);
}
