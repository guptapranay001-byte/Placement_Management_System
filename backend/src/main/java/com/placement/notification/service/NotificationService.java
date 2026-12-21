package com.placement.notification.service;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.SortValidationUtil;
import com.placement.notification.dto.*;
import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationAnnouncement;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.event.EmailNotificationBatchEvent;
import com.placement.notification.event.EmailNotificationPayload;
import com.placement.notification.event.NotificationDeliveryItem;
import com.placement.notification.event.PlacementNotificationEvent;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.notification.repository.NotificationSpecifications;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Core notification workflows covering user inbox operations, administrative announcements,
 * and idempotent post-commit event notification recording.
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Set<NotificationType> ALLOWED_ANNOUNCEMENT_TYPES = EnumSet.of(
            NotificationType.PLACEMENT_ANNOUNCEMENT,
            NotificationType.GENERAL_ANNOUNCEMENT,
            NotificationType.SYSTEM_NOTIFICATION
    );

    private static final Set<String> ALLOWED_NOTIFICATION_SORT_PROPERTIES = Set.of(
            "id",
            "title",
            "notificationType",
            "read",
            "readAt",
            "createdAt",
            "updatedAt"
    );

    private static final String ALLOWED_NOTIFICATION_SORT_LIST =
            "id, title, notificationType, read, readAt, createdAt, updatedAt";

    private static final Set<String> ALLOWED_ANNOUNCEMENT_SORT_PROPERTIES = Set.of(
            "id",
            "title",
            "notificationType",
            "recipientCount",
            "createdAt"
    );

    private static final String ALLOWED_ANNOUNCEMENT_SORT_LIST =
            "id, title, notificationType, recipientCount, createdAt";

    private final NotificationRepository notificationRepository;
    private final NotificationAnnouncementRepository announcementRepository;
    private final UserAccountLookupService userAccountLookupService;
    private final NotificationMapper notificationMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    // --- Authenticated User Operations ---

    @Transactional(readOnly = true)
    public PagedResponse<NotificationResponse> listMyNotifications(
            Long userId,
            NotificationType notificationType,
            Boolean isRead,
            LocalDateTime dateFrom,
            LocalDateTime dateTo,
            String search,
            Pageable pageable
    ) {
        validateSort(pageable, ALLOWED_NOTIFICATION_SORT_PROPERTIES, ALLOWED_NOTIFICATION_SORT_LIST);
        validateDateRange(dateFrom, dateTo);
        Specification<Notification> spec = NotificationSpecifications.filterForUser(
                userId, notificationType, isRead, dateFrom, dateTo, search
        );
        Page<NotificationResponse> page = notificationRepository.findAll(spec, pageable)
                .map(notificationMapper::toUserResponse);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public NotificationResponse getMyNotification(Long userId, Long notificationId) {
        Notification notification = loadOwnedNotification(userId, notificationId);
        return notificationMapper.toUserResponse(notification);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(Long userId) {
        long count = notificationRepository.countByRecipientUserIdAndReadFalse(userId);
        return UnreadCountResponse.builder().unreadCount(count).build();
    }

    @Transactional
    public NotificationResponse markAsRead(Long userId, Long notificationId) {
        Notification notification = loadOwnedNotification(userId, notificationId);
        if (notification.markAsRead(now())) {
            notification = notificationRepository.save(notification);
        }
        return notificationMapper.toUserResponse(notification);
    }

    @Transactional
    public BulkNotificationActionResponse markAllAsRead(Long userId) {
        int updatedCount = notificationRepository.markAllAsReadByRecipientUserId(userId, now());
        return BulkNotificationActionResponse.builder().affectedCount(updatedCount).build();
    }

    @Transactional
    public void deleteMyNotification(Long userId, Long notificationId) {
        Notification notification = loadOwnedNotification(userId, notificationId);
        notificationRepository.delete(notification);
    }

    @Transactional
    public BulkNotificationActionResponse deleteReadNotifications(Long userId) {
        int deletedCount = notificationRepository.deleteAllReadByRecipientUserId(userId);
        return BulkNotificationActionResponse.builder().affectedCount(deletedCount).build();
    }

    // --- Admin Operations ---

    @Transactional
    public AnnouncementResponse createAnnouncement(Long adminUserId, CreateAnnouncementRequest request) {
        boolean hasRoles = request.getRecipientRoles() != null && !request.getRecipientRoles().isEmpty();
        boolean hasUsers = request.getRecipientUserIds() != null && !request.getRecipientUserIds().isEmpty();
        if (!hasRoles && !hasUsers) {
            throw new BadRequestException("Specify at least one recipient role or specific recipient user ID");
        }

        NotificationType type = request.getNotificationType() != null
                ? request.getNotificationType()
                : NotificationType.GENERAL_ANNOUNCEMENT;
        if (!ALLOWED_ANNOUNCEMENT_TYPES.contains(type)) {
            throw new BadRequestException(
                    "Invalid announcement notificationType. Allowed values: PLACEMENT_ANNOUNCEMENT, GENERAL_ANNOUNCEMENT, SYSTEM_NOTIFICATION"
            );
        }

        String sanitizedActionUrl = normalizeAndValidateActionUrl(request.getActionUrl());
        User adminUser = userAccountLookupService.getRequiredUser(adminUserId);

        Map<Long, User> recipientsById = new LinkedHashMap<>();
        if (hasRoles) {
            for (User user : userAccountLookupService.findEnabledUsersByRoles(request.getRecipientRoles())) {
                recipientsById.putIfAbsent(user.getId(), user);
            }
        }
        if (hasUsers) {
            for (User user : userAccountLookupService.getRequiredEnabledUsersByIds(request.getRecipientUserIds())) {
                recipientsById.putIfAbsent(user.getId(), user);
            }
        }
        if (recipientsById.isEmpty()) {
            throw new BadRequestException("No enabled recipients matched the target roles or user IDs");
        }

        NotificationAnnouncement announcement = new NotificationAnnouncement();
        announcement.setCreatedByUser(adminUser);
        announcement.setTitle(request.getTitle().trim());
        announcement.setMessage(request.getMessage().trim());
        announcement.setNotificationType(type);
        announcement.setTargetRoles(formatTargetRoles(request.getRecipientRoles(), hasUsers));
        announcement.setActionUrl(sanitizedActionUrl);
        announcement.setRecipientCount(recipientsById.size());
        announcement.setCreatedAt(now());
        NotificationAnnouncement savedAnnouncement = announcementRepository.save(announcement);

        String eventKey = "ANN:" + savedAnnouncement.getId();
        LocalDateTime createdTime = savedAnnouncement.getCreatedAt();
        List<Notification> notifications = new ArrayList<>(recipientsById.size());
        List<EmailNotificationPayload> emailPayloads = new ArrayList<>(recipientsById.size());

        for (User recipient : recipientsById.values()) {
            Notification notification = new Notification();
            notification.setRecipientUser(recipient);
            notification.setAnnouncement(savedAnnouncement);
            notification.setTitle(savedAnnouncement.getTitle());
            notification.setMessage(savedAnnouncement.getMessage());
            notification.setNotificationType(type);
            notification.setRelatedEntityType("ANNOUNCEMENT");
            notification.setRelatedEntityId(savedAnnouncement.getId());
            notification.setActionUrl(sanitizedActionUrl);
            notification.setEventKey(eventKey);
            notification.setCreatedAt(createdTime);
            notification.setUpdatedAt(createdTime);
            notifications.add(notification);

            emailPayloads.add(new EmailNotificationPayload(
                    recipient.getEmail(),
                    recipient.getFullName(),
                    type,
                    savedAnnouncement.getTitle(),
                    savedAnnouncement.getMessage(),
                    sanitizedActionUrl,
                    "ANNOUNCEMENT",
                    savedAnnouncement.getId()
            ));
        }

        notificationRepository.saveAll(notifications);
        eventPublisher.publishEvent(new EmailNotificationBatchEvent(emailPayloads));
        return notificationMapper.toAnnouncementResponse(savedAnnouncement);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminNotificationResponse> listAllNotificationsForAdmin(
            Long recipientUserId,
            UserRole recipientRole,
            NotificationType notificationType,
            Boolean isRead,
            LocalDateTime dateFrom,
            LocalDateTime dateTo,
            String search,
            Pageable pageable
    ) {
        validateSort(pageable, ALLOWED_NOTIFICATION_SORT_PROPERTIES, ALLOWED_NOTIFICATION_SORT_LIST);
        validateDateRange(dateFrom, dateTo);
        Specification<Notification> spec = NotificationSpecifications.filterForAdmin(
                recipientUserId, recipientRole, notificationType, isRead, dateFrom, dateTo, search
        );
        Page<AdminNotificationResponse> page = notificationRepository.findAll(spec, pageable)
                .map(notificationMapper::toAdminResponse);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AnnouncementResponse> listAnnouncementsForAdmin(Pageable pageable) {
        validateSort(pageable, ALLOWED_ANNOUNCEMENT_SORT_PROPERTIES, ALLOWED_ANNOUNCEMENT_SORT_LIST);
        Page<AnnouncementResponse> page = announcementRepository.findAll(pageable)
                .map(notificationMapper::toAnnouncementResponse);
        return PagedResponse.from(page);
    }

    // --- Event-Driven Notification Recording ---

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<EmailNotificationPayload> recordEventNotifications(PlacementNotificationEvent event) {
        if (event == null) {
            return List.of();
        }
        LocalDateTime timestamp = now();
        List<NotificationDeliveryItem> rawItems = event.getItems();

        Set<Long> requestedItemUserIds = new LinkedHashSet<>();
        for (NotificationDeliveryItem item : rawItems) {
            if (item.recipientUserId() != null) {
                requestedItemUserIds.add(item.recipientUserId());
            }
        }
        Map<Long, User> itemUsersById = userAccountLookupService.getRequiredUsersByIds(requestedItemUserIds);

        Set<Long> seenUserIds = new LinkedHashSet<>();
        List<PendingEventNotification> candidates = new ArrayList<>();

        for (NotificationDeliveryItem item : rawItems) {
            Long recipientId = item.recipientUserId();
            if (recipientId == null || !seenUserIds.add(recipientId)) {
                continue;
            }
            User recipient = itemUsersById.get(recipientId);
            if (recipient == null || !recipient.isEnabled()) {
                continue;
            }
            candidates.add(new PendingEventNotification(recipient, item));
        }

        NotificationDeliveryItem adminTemplate = event.getAdminTemplate();
        if (adminTemplate != null) {
            List<User> admins = userAccountLookupService.findEnabledUsersByRoles(List.of(UserRole.SUPER_ADMIN));
            for (User admin : admins) {
                if (!seenUserIds.add(admin.getId())) {
                    continue;
                }
                candidates.add(new PendingEventNotification(admin, adminTemplate));
            }
        }

        if (candidates.isEmpty()) {
            return List.of();
        }

        Set<Long> eventCheckUserIds = new LinkedHashSet<>();
        Set<String> eventKeys = new LinkedHashSet<>();
        for (PendingEventNotification candidate : candidates) {
            if (StringUtils.hasText(candidate.item().eventKey())) {
                eventCheckUserIds.add(candidate.recipient().getId());
                eventKeys.add(candidate.item().eventKey());
            }
        }

        Set<RecipientEventKey> existingPairs = Collections.emptySet();
        if (!eventCheckUserIds.isEmpty() && !eventKeys.isEmpty()) {
            List<Tuple> existingRows = notificationRepository.findExistingRecipientEventKeys(eventCheckUserIds, eventKeys);
            existingPairs = new HashSet<>(existingRows.size());
            for (Tuple row : existingRows) {
                Long existingUserId = row.get(0, Long.class);
                String existingKey = row.get(1, String.class);
                if (existingUserId != null && existingKey != null) {
                    existingPairs.add(new RecipientEventKey(existingUserId, existingKey));
                }
            }
        }

        List<Notification> toSave = new ArrayList<>(candidates.size());
        List<EmailNotificationPayload> emailPayloads = new ArrayList<>(candidates.size());
        for (PendingEventNotification candidate : candidates) {
            User recipient = candidate.recipient();
            NotificationDeliveryItem item = candidate.item();
            String eventKey = item.eventKey();
            if (StringUtils.hasText(eventKey)
                    && existingPairs.contains(new RecipientEventKey(recipient.getId(), eventKey))) {
                continue;
            }
            addNotificationCandidate(recipient, item, timestamp, toSave, emailPayloads);
        }

        if (!toSave.isEmpty()) {
            notificationRepository.saveAll(toSave);
        }
        return emailPayloads;
    }

    private void addNotificationCandidate(
            User recipient,
            NotificationDeliveryItem item,
            LocalDateTime timestamp,
            List<Notification> toSave,
            List<EmailNotificationPayload> emailPayloads
    ) {
        String eventKey = item.eventKey();
        Notification notification = new Notification();
        notification.setRecipientUser(recipient);
        notification.setTitle(item.title());
        notification.setMessage(item.message());
        notification.setNotificationType(item.notificationType());
        notification.setRelatedEntityType(item.relatedEntityType());
        notification.setRelatedEntityId(item.relatedEntityId());
        notification.setActionUrl(item.actionUrl());
        notification.setEventKey(eventKey);
        notification.setCreatedAt(timestamp);
        notification.setUpdatedAt(timestamp);
        toSave.add(notification);

        emailPayloads.add(new EmailNotificationPayload(
                recipient.getEmail(),
                recipient.getFullName(),
                item.notificationType(),
                item.title(),
                item.message(),
                item.actionUrl(),
                item.relatedEntityType(),
                item.relatedEntityId()
        ));
    }

    private Notification loadOwnedNotification(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findDetailedById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + notificationId));
        if (!notification.getRecipientUser().getId().equals(userId)) {
            throw new ForbiddenOperationException("You are not authorized to access this notification");
        }
        return notification;
    }

    private void validateDateRange(LocalDateTime dateFrom, LocalDateTime dateTo) {
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new BadRequestException("dateFrom cannot be after dateTo");
        }
    }

    private String normalizeAndValidateActionUrl(String actionUrl) {
        if (!StringUtils.hasText(actionUrl)) {
            return null;
        }
        String trimmed = actionUrl.trim();
        boolean validRelative = trimmed.startsWith("/") && !trimmed.startsWith("//");
        boolean validAbsolute = trimmed.startsWith("http://") || trimmed.startsWith("https://");
        if (!validRelative && !validAbsolute) {
            throw new BadRequestException("actionUrl must be an application path starting with '/' or an HTTP(S) URL");
        }
        return trimmed;
    }

    private String formatTargetRoles(Set<UserRole> roles, boolean hasTargetedUsers) {
        List<String> parts = new ArrayList<>();
        if (roles != null && !roles.isEmpty()) {
            roles.stream()
                    .map(Enum::name)
                    .sorted()
                    .forEach(parts::add);
        }
        if (hasTargetedUsers) {
            parts.add("TARGETED_USERS");
        }
        return parts.stream().collect(Collectors.joining(","));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private void validateSort(Pageable pageable, Set<String> allowedProperties, String allowedList) {
        SortValidationUtil.validateSort(pageable, allowedProperties, allowedList);
    }

    private record PendingEventNotification(User recipient, NotificationDeliveryItem item) {
    }

    private record RecipientEventKey(Long userId, String eventKey) {
    }
}
