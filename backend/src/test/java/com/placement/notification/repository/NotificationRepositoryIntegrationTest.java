package com.placement.notification.repository;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class NotificationRepositoryIntegrationTest {

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void uniqueEventKey_allowsMultipleRecipientsForSameEventButRejectsDuplicatePerRecipient() {
        User student = saveUser("Student One", "s1.notif@college.edu", UserRole.STUDENT);
        User company = saveUser("Company One", "c1.notif@corp.com", UserRole.COMPANY);

        Notification n1 = buildNotification(student, "Applied", "App 10 submitted", NotificationType.APPLICATION_SUBMITTED, "APP:10:SUBMITTED");
        Notification n2 = buildNotification(company, "New App", "Student applied", NotificationType.APPLICATION_SUBMITTED, "APP:10:SUBMITTED");
        notificationRepository.saveAndFlush(n1);
        notificationRepository.saveAndFlush(n2);

        Notification duplicateForStudent = buildNotification(student, "Applied", "App 10 retry", NotificationType.APPLICATION_SUBMITTED, "APP:10:SUBMITTED");
        assertThatThrownBy(() -> notificationRepository.saveAndFlush(duplicateForStudent))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void bulkMarkAllAsReadAndDeleteRead_preserveAlreadyReadTimestampsAndOtherUsersData() {
        User alice = saveUser("Alice", "alice.notif@college.edu", UserRole.STUDENT);
        User bob = saveUser("Bob", "bob.notif@college.edu", UserRole.STUDENT);

        LocalDateTime yesterday = LocalDateTime.now().minusDays(1).withNano(0);
        LocalDateTime now = LocalDateTime.now().withNano(0);

        Notification aliceAlreadyRead = buildNotification(alice, "Old Read", "Old message", NotificationType.GENERAL_ANNOUNCEMENT, null);
        aliceAlreadyRead.setRead(true);
        aliceAlreadyRead.setReadAt(yesterday);
        notificationRepository.saveAndFlush(aliceAlreadyRead);

        Notification aliceUnread1 = buildNotification(alice, "Interview Tomorrow", "Round 1 technical", NotificationType.INTERVIEW_SCHEDULED, "INT:1:SCHEDULED");
        Notification aliceUnread2 = buildNotification(alice, "Offer Released", "Check CTC", NotificationType.OFFER_RELEASED, "OFFER:1:RELEASED");
        Notification bobUnread = buildNotification(bob, "Bob Unread", "Keep intact", NotificationType.OFFER_RELEASED, "OFFER:2:RELEASED");
        notificationRepository.saveAndFlush(aliceUnread1);
        notificationRepository.saveAndFlush(aliceUnread2);
        notificationRepository.saveAndFlush(bobUnread);

        assertThat(notificationRepository.countByRecipientUserIdAndReadFalse(alice.getId())).isEqualTo(2);

        int updated = notificationRepository.markAllAsReadByRecipientUserId(alice.getId(), now);
        assertThat(updated).isEqualTo(2);
        assertThat(notificationRepository.countByRecipientUserIdAndReadFalse(alice.getId())).isZero();

        // Previously read notification retains its original readAt timestamp
        Notification reloadedOld = notificationRepository.findById(aliceAlreadyRead.getId()).orElseThrow();
        assertThat(reloadedOld.getReadAt()).isEqualTo(yesterday);

        // Bulk delete read removes only Alice's read rows, leaving Bob's untouched
        int deleted = notificationRepository.deleteAllReadByRecipientUserId(alice.getId());
        assertThat(deleted).isEqualTo(3);
        assertThat(notificationRepository.countByRecipientUserIdAndReadFalse(bob.getId())).isEqualTo(1);
    }

    @Test
    void specifications_filterByTypeReadStatusDateRangeAndSearch() {
        User student = saveUser("Ishita Verma", "ishita.spec@college.edu", UserRole.STUDENT);
        LocalDateTime base = LocalDateTime.of(2026, 12, 20, 12, 0);

        Notification oldInterview = buildNotification(
                student, "Technical Interview", "Scheduled with Acme Corp", NotificationType.INTERVIEW_SCHEDULED, "INT:55:SCHEDULED"
        );
        oldInterview.setCreatedAt(base.minusDays(5));
        oldInterview.setRead(true);
        oldInterview.setReadAt(base.minusDays(4));
        notificationRepository.saveAndFlush(oldInterview);

        Notification recentOffer = buildNotification(
                student, "Acme Offer Released", "Respond before deadline", NotificationType.OFFER_RELEASED, "OFFER:55:RELEASED"
        );
        recentOffer.setCreatedAt(base);
        notificationRepository.saveAndFlush(recentOffer);

        Page<Notification> userFiltered = notificationRepository.findAll(
                NotificationSpecifications.filterForUser(
                        student.getId(),
                        NotificationType.OFFER_RELEASED,
                        false,
                        base.minusHours(1),
                        base.plusHours(1),
                        "acme"
                ),
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        assertThat(userFiltered.getTotalElements()).isEqualTo(1);
        assertThat(userFiltered.getContent().getFirst().getTitle()).isEqualTo("Acme Offer Released");

        Page<Notification> adminFiltered = notificationRepository.findAll(
                NotificationSpecifications.filterForAdmin(
                        null,
                        UserRole.STUDENT,
                        null,
                        null,
                        null,
                        null,
                        "ishita.spec"
                ),
                PageRequest.of(0, 10)
        );
        assertThat(adminFiltered.getTotalElements()).isEqualTo(2);
    }

    private User saveUser(String name, String email, UserRole role) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword("encoded");
        u.setRole(role);
        u.setEnabled(true);
        return userRepository.saveAndFlush(u);
    }

    private Notification buildNotification(
            User recipient,
            String title,
            String message,
            NotificationType type,
            String eventKey
    ) {
        Notification n = new Notification();
        n.setRecipientUser(recipient);
        n.setTitle(title);
        n.setMessage(message);
        n.setNotificationType(type);
        n.setEventKey(eventKey);
        return n;
    }
}
