package com.placement.notification.service;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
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
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private NotificationAnnouncementRepository announcementRepository;
    @Mock
    private UserAccountLookupService userAccountLookupService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AdminScopeResolver adminScopeResolver;

    private NotificationService notificationService;
    private User studentUser;
    private User otherUser;
    private User adminUser;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(
                notificationRepository,
                announcementRepository,
                userAccountLookupService,
                new NotificationMapper(),
                eventPublisher,
                FIXED_CLOCK,
                new BranchAccessService(adminScopeResolver)
        );
        lenient().when(adminScopeResolver.resolveForUser(1L))
                .thenReturn(new AdminScope(1L, UserRole.SUPER_ADMIN, null));

        studentUser = buildUser(10L, "Ishita Verma", "ishita@college.edu", UserRole.STUDENT);
        otherUser = buildUser(11L, "Rohan Kapoor", "rohan@college.edu", UserRole.STUDENT);
        adminUser = buildUser(1L, "Admin User", "admin@college.edu", UserRole.SUPER_ADMIN);
    }

    @Test
    void markAsRead_isIdempotentAndPreservesInitialReadAtTimestamp() {
        Notification notification = buildNotification(100L, studentUser, false, null);
        when(notificationRepository.findDetailedById(100L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationResponse first = notificationService.markAsRead(10L, 100L);
        assertThat(first.isRead()).isTrue();
        LocalDateTime firstReadAt = first.getReadAt();
        assertThat(firstReadAt).isEqualTo(LocalDateTime.of(2026, 12, 20, 10, 0, 0));

        // Second markAsRead should not re-save or alter readAt
        NotificationResponse second = notificationService.markAsRead(10L, 100L);
        assertThat(second.isRead()).isTrue();
        assertThat(second.getReadAt()).isEqualTo(firstReadAt);
        verify(notificationRepository, times(1)).save(notification);
    }

    @Test
    void getAndModifyNotification_rejectsCrossUserAccess() {
        Notification notification = buildNotification(101L, studentUser, false, null);
        when(notificationRepository.findDetailedById(101L)).thenReturn(Optional.of(notification));

        assertThatThrownBy(() -> notificationService.getMyNotification(11L, 101L))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> notificationService.markAsRead(11L, 101L))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> notificationService.deleteMyNotification(11L, 101L))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(notificationRepository, never()).delete(any(Notification.class));
    }

    @Test
    void bulkActions_returnUnreadAndDeletedCounts() {
        when(notificationRepository.countByRecipientUserIdAndReadFalse(10L)).thenReturn(4L);
        when(notificationRepository.markAllAsReadByRecipientUserId(eq(10L), any(LocalDateTime.class))).thenReturn(3);
        when(notificationRepository.deleteAllReadByRecipientUserId(10L)).thenReturn(2);

        UnreadCountResponse unread = notificationService.getUnreadCount(10L);
        BulkNotificationActionResponse marked = notificationService.markAllAsRead(10L);
        BulkNotificationActionResponse deleted = notificationService.deleteReadNotifications(10L);

        assertThat(unread.getUnreadCount()).isEqualTo(4L);
        assertThat(marked.getAffectedCount()).isEqualTo(3L);
        assertThat(deleted.getAffectedCount()).isEqualTo(2L);
    }

    @Test
    void createAnnouncement_deduplicatesRecipientsBetweenRolesAndUserIds() {
        CreateAnnouncementRequest req = CreateAnnouncementRequest.builder()
                .title("Placement Orientation")
                .message("Mandatory orientation tomorrow at 10 AM.")
                .notificationType(NotificationType.PLACEMENT_ANNOUNCEMENT)
                .recipientRoles(Set.of(UserRole.STUDENT))
                .recipientUserIds(Set.of(10L, 11L))
                .actionUrl("/student/drives")
                .build();

        when(userAccountLookupService.getRequiredUser(1L)).thenReturn(adminUser);
        when(userAccountLookupService.findEnabledUsersByRoles(Set.of(UserRole.STUDENT)))
                .thenReturn(List.of(studentUser, otherUser));
        when(userAccountLookupService.getRequiredEnabledUsersByIds(Set.of(10L, 11L)))
                .thenReturn(List.of(studentUser, otherUser));
        when(announcementRepository.save(any(NotificationAnnouncement.class))).thenAnswer(inv -> {
            NotificationAnnouncement a = inv.getArgument(0);
            a.setId(55L);
            return a;
        });
        when(notificationRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        AnnouncementResponse res = notificationService.createAnnouncement(1L, req);

        assertThat(res.getId()).isEqualTo(55L);
        assertThat(res.getRecipientCount()).isEqualTo(2);
        assertThat(res.getTargetRoles()).isEqualTo("STUDENT,TARGETED_USERS");

        ArgumentCaptor<List<Notification>> savedCaptor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(savedCaptor.capture());
        assertThat(savedCaptor.getValue()).hasSize(2);

        ArgumentCaptor<EmailNotificationBatchEvent> emailCaptor = ArgumentCaptor.forClass(EmailNotificationBatchEvent.class);
        verify(eventPublisher).publishEvent(emailCaptor.capture());
        assertThat(emailCaptor.getValue().emails()).hasSize(2);
    }

    @Test
    void createAnnouncement_rejectsMissingRecipientsAndUnsafeActionUrls() {
        CreateAnnouncementRequest noRecipients = CreateAnnouncementRequest.builder()
                .title("Test")
                .message("Body")
                .build();
        assertThatThrownBy(() -> notificationService.createAnnouncement(1L, noRecipients))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("recipient");

        CreateAnnouncementRequest unsafeUrl = CreateAnnouncementRequest.builder()
                .title("Test")
                .message("Body")
                .recipientRoles(Set.of(UserRole.STUDENT))
                .actionUrl("javascript:alert(1)")
                .build();
        assertThatThrownBy(() -> notificationService.createAnnouncement(1L, unsafeUrl))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("actionUrl");

        CreateAnnouncementRequest badType = CreateAnnouncementRequest.builder()
                .title("Test")
                .message("Body")
                .notificationType(NotificationType.OFFER_ACCEPTED)
                .recipientRoles(Set.of(UserRole.STUDENT))
                .build();
        assertThatThrownBy(() -> notificationService.createAnnouncement(1L, badType))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("announcement");
    }

    @Test
    void recordEventNotifications_skipsDuplicatesAndDisabledUsers() {
        User disabledCompanyUser = buildUser(20L, "Disabled Corp", "disabled@corp.com", UserRole.COMPANY);
        disabledCompanyUser.setEnabled(false);

        jakarta.persistence.Tuple existingTuple = mock(jakarta.persistence.Tuple.class);
        when(existingTuple.get(0, Long.class)).thenReturn(10L);
        when(existingTuple.get(1, String.class)).thenReturn("OFFER:99:RELEASED");

        when(userAccountLookupService.getRequiredUsersByIds(argThat(ids -> ids.containsAll(List.of(10L, 20L)))))
                .thenReturn(Map.of(10L, studentUser, 20L, disabledCompanyUser));
        when(userAccountLookupService.findEnabledUsersByRoles(List.of(UserRole.SUPER_ADMIN)))
                .thenReturn(List.of(adminUser));
        when(notificationRepository.findExistingRecipientEventKeys(
                argThat(ids -> ids.containsAll(List.of(10L, 1L))),
                argThat(keys -> keys.contains("OFFER:99:RELEASED"))
        )).thenReturn(List.of(existingTuple));
        when(notificationRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        PlacementNotificationEvent event = mock(PlacementNotificationEvent.class);
        when(event.getItems()).thenReturn(List.of(
                new NotificationDeliveryItem(
                        10L, studentUser.getEmail(), studentUser.getFullName(),
                        NotificationType.OFFER_RELEASED, "Offer Released", "Offer msg",
                        "OFFER", 99L, "/student/offers/99", "OFFER:99:RELEASED"
                ),
                new NotificationDeliveryItem(
                        20L, disabledCompanyUser.getEmail(), disabledCompanyUser.getFullName(),
                        NotificationType.OFFER_RELEASED, "Offer Released", "Offer msg",
                        "OFFER", 99L, "/company/offers/99", "OFFER:99:RELEASED"
                )
        ));
        when(event.getAdminTemplate()).thenReturn(
                new NotificationDeliveryItem(
                        null, null, null,
                        NotificationType.OFFER_RELEASED, "Offer Released", "Admin offer msg",
                        "OFFER", 99L, "/admin/offers/99", "OFFER:99:RELEASED"
                )
        );

        List<EmailNotificationPayload> emails = notificationService.recordEventNotifications(event);

        // Only admin was saved (student was duplicate; company user was disabled)
        assertThat(emails).hasSize(1);
        assertThat(emails.getFirst().recipientEmail()).isEqualTo("admin@college.edu");
        verify(notificationRepository).saveAll(argThat(list -> ((List<?>) list).size() == 1));
    }

    @Test
    void getMyNotification_throwsNotFoundWhenMissing() {
        when(notificationRepository.findDetailedById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> notificationService.getMyNotification(10L, 999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private User buildUser(Long id, String fullName, String email, UserRole role) {
        User u = new User();
        u.setId(id);
        u.setFullName(fullName);
        u.setEmail(email);
        u.setRole(role);
        u.setEnabled(true);
        return u;
    }

    private Notification buildNotification(Long id, User recipient, boolean read, LocalDateTime readAt) {
        Notification n = new Notification();
        n.setId(id);
        n.setRecipientUser(recipient);
        n.setTitle("Test Notification");
        n.setMessage("Notification details");
        n.setNotificationType(NotificationType.SYSTEM_NOTIFICATION);
        n.setRead(read);
        n.setReadAt(readAt);
        n.setCreatedAt(LocalDateTime.now(FIXED_CLOCK));
        n.setUpdatedAt(LocalDateTime.now(FIXED_CLOCK));
        return n;
    }
}
