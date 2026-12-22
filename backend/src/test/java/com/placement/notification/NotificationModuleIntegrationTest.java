package com.placement.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.support.CapturingTestMailSender;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.dto.InterviewFeedbackRequest;
import com.placement.interview.dto.ScheduleInterviewRequest;
import com.placement.interview.dto.UpdateInterviewRequest;
import com.placement.interview.dto.UpdateInterviewStatusRequest;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.dto.CreateAnnouncementRequest;
import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.event.PlacementNotificationEvent;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.notification.service.NotificationService;
import com.placement.offer.dto.CreateOfferRequest;
import com.placement.offer.dto.StudentOfferDecisionRequest;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.offer.service.OfferExpiryScheduler;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.StudentVerificationRequest;
import com.placement.student.dto.UpdateSkillsRequest;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class NotificationModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private NotificationService notificationService;
    @Autowired
    private OfferExpiryScheduler offerExpiryScheduler;

    @Autowired
    private AttendanceRepository attendanceRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private NotificationAnnouncementRepository announcementRepository;
    @Autowired
    private OfferRepository offerRepository;
    @Autowired
    private InterviewRepository interviewRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;
    @Autowired
    private ResumeRepository resumeRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private EmailVerificationOtpRepository emailVerificationOtpRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CapturingTestMailSender capturingTestMailSender;

    @BeforeEach
    @AfterEach
    void cleanupDatabaseInForeignKeyOrder() {
        attendanceRepository.deleteAllInBatch();
        notificationRepository.deleteAllInBatch();
        announcementRepository.deleteAllInBatch();
        offerRepository.deleteAllInBatch();
        interviewRepository.deleteAllInBatch();
        applicationRepository.deleteAllInBatch();
        resumeRepository.deleteAllInBatch();
        driveRepository.deleteAllInBatch();
        companyRepository.deleteAllInBatch();
        studentRepository.deleteAllInBatch();
        refreshTokenRepository.deleteAllInBatch();
        emailVerificationOtpRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        capturingTestMailSender.clear();
    }

    @Test
    void applicationInterviewAndOfferEvents_deliverEndToEndNotificationsWithoutSensitiveLeaks() throws Exception {
        String adminToken = createAdminAndLogin("notif.admin@college.edu");
        User adminUser = userRepository.findByEmail("notif.admin@college.edu").orElseThrow();

        String companyToken = registerAndExtractToken("Acme Recruiter", "hr@acme-notif.com", UserRole.COMPANY);
        User companyUser = userRepository.findByEmail("hr@acme-notif.com").orElseThrow();
        long companyId = setupVerifiedCompany(adminToken, companyToken, "Acme Notifications Inc");

        String student1Token = registerAndExtractToken("Ishita Verma", "ishita.notif.cse27@jecrc.ac.in", UserRole.STUDENT);
        User student1User = userRepository.findByEmail("ishita.notif.cse27@jecrc.ac.in").orElseThrow();
        setupVerifiedStudent(adminToken, student1Token, "23BCON901");

        String student2Token = registerAndExtractToken("Rohan Kapoor", "rohan.notif.it27@jecrc.ac.in", UserRole.STUDENT);
        setupVerifiedStudent(adminToken, student2Token, "23BCON902");

        String student3Token = registerAndExtractToken("Kiran Rao", "kiran.notif.ece27@jecrc.ac.in", UserRole.STUDENT);
        User student3User = userRepository.findByEmail("kiran.notif.ece27@jecrc.ac.in").orElseThrow();
        setupVerifiedStudent(adminToken, student3Token, "23BCON903");

        long driveId = createOpenDrive(adminToken, companyId, "Backend Engineer");

        // 1. Application submission -> Student, Company, and Admin all notified
        long app1Id = applyToDrive(student1Token, driveId);
        long app2Id = applyToDrive(student2Token, driveId);
        long app3RejectId = applyToDrive(student3Token, driveId);

        assertUserHasNotification(student1User.getId(), NotificationType.APPLICATION_SUBMITTED);
        assertUserHasNotification(companyUser.getId(), NotificationType.APPLICATION_SUBMITTED);
        assertUserHasNotification(adminUser.getId(), NotificationType.APPLICATION_SUBMITTED);

        // 2. Application status transitions: UNDER_REVIEW, SHORTLISTED, REJECTED, WITHDRAWN, SELECTED
        updateApplicationStatus(companyToken, app1Id, ApplicationStatus.UNDER_REVIEW, "CONFIDENTIAL_NOTE_1", null);
        assertUserHasNotification(student1User.getId(), NotificationType.APPLICATION_UNDER_REVIEW);

        updateApplicationStatus(companyToken, app1Id, ApplicationStatus.SHORTLISTED, "CONFIDENTIAL_NOTE_2", null);
        assertUserHasNotification(student1User.getId(), NotificationType.APPLICATION_SHORTLISTED);

        updateApplicationStatus(companyToken, app3RejectId, ApplicationStatus.UNDER_REVIEW, null, null);
        updateApplicationStatus(companyToken, app3RejectId, ApplicationStatus.REJECTED, null, "CONFIDENTIAL_REJECTION_REASON");
        assertUserHasNotification(student3User.getId(), NotificationType.APPLICATION_REJECTED);

        mockMvc.perform(patch("/api/v1/applications/{id}/withdraw", app2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student2Token))
                .andExpect(status().isOk());
        assertUserHasNotification(companyUser.getId(), NotificationType.APPLICATION_WITHDRAWN);

        // 3. Interview scheduling, cancellation, rescheduling, completion & feedback privacy
        LocalDateTime initialSlot = LocalDateTime.now().plusDays(3).withNano(0);
        ScheduleInterviewRequest cancelCandidateReq = new ScheduleInterviewRequest();
        cancelCandidateReq.setApplicationId(app1Id);
        cancelCandidateReq.setRoundName("Technical Round 1");
        cancelCandidateReq.setRoundNumber(1);
        cancelCandidateReq.setInterviewType(InterviewType.TECHNICAL);
        cancelCandidateReq.setInterviewMode(InterviewMode.ONLINE);
        cancelCandidateReq.setScheduledAt(initialSlot.minusHours(4));
        cancelCandidateReq.setDurationMinutes(45);
        cancelCandidateReq.setMeetingLink("https://meet.example.com/round1-cancelled");
        cancelCandidateReq.setInterviewerName("Arjun Mehta");
        cancelCandidateReq.setInterviewerEmail("arjun@acme-notif.com");
        long cancelledInterviewId = extractId(mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelCandidateReq)))
                .andExpect(status().isCreated())
                .andReturn());
        UpdateInterviewStatusRequest cancelReq = new UpdateInterviewStatusRequest();
        cancelReq.setStatus(InterviewStatus.CANCELLED);
        cancelReq.setInternalRemarks("TOP_SECRET_CANCEL_NOTE");
        mockMvc.perform(patch("/api/v1/interviews/company/{id}/status", cancelledInterviewId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isOk());
        assertUserHasNotification(student1User.getId(), NotificationType.INTERVIEW_CANCELLED);
        assertUserHasNotification(adminUser.getId(), NotificationType.INTERVIEW_CANCELLED);

        ScheduleInterviewRequest scheduleReq = new ScheduleInterviewRequest();
        scheduleReq.setApplicationId(app1Id);
        scheduleReq.setRoundName("Technical Round 1");
        scheduleReq.setRoundNumber(1);
        scheduleReq.setInterviewType(InterviewType.TECHNICAL);
        scheduleReq.setInterviewMode(InterviewMode.ONLINE);
        scheduleReq.setScheduledAt(initialSlot);
        scheduleReq.setDurationMinutes(60);
        scheduleReq.setMeetingLink("https://meet.example.com/round1");
        scheduleReq.setInterviewerName("Arjun Mehta");
        scheduleReq.setInterviewerEmail("arjun@acme-notif.com");
        scheduleReq.setInternalRemarks("TOP_SECRET_SCHEDULE_REMARK");

        MvcResult intRes = mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scheduleReq)))
                .andExpect(status().isCreated())
                .andReturn();
        long interviewId = extractId(intRes);
        assertUserHasNotification(student1User.getId(), NotificationType.INTERVIEW_SCHEDULED);
        assertUserHasNotification(adminUser.getId(), NotificationType.INTERVIEW_SCHEDULED);

        // Reschedule interview -> INTERVIEW_RESCHEDULED
        UpdateInterviewRequest reschedReq = new UpdateInterviewRequest();
        reschedReq.setRoundName("Technical Round 1");
        reschedReq.setRoundNumber(1);
        reschedReq.setInterviewType(InterviewType.TECHNICAL);
        reschedReq.setInterviewMode(InterviewMode.OFFLINE);
        reschedReq.setScheduledAt(initialSlot.plusDays(1));
        reschedReq.setDurationMinutes(75);
        reschedReq.setInterviewLocation("Placement Block Room 204");
        reschedReq.setInterviewerName("Arjun Mehta");
        reschedReq.setInterviewerEmail("arjun@acme-notif.com");
        mockMvc.perform(put("/api/v1/interviews/company/{id}", interviewId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reschedReq)))
                .andExpect(status().isOk());
        assertUserHasNotification(student1User.getId(), NotificationType.INTERVIEW_RESCHEDULED);

        // Complete interview -> INTERVIEW_COMPLETED
        UpdateInterviewStatusRequest completeReq = new UpdateInterviewStatusRequest();
        completeReq.setStatus(InterviewStatus.COMPLETED);
        completeReq.setInternalRemarks("CONFIDENTIAL_INTERNAL_COMPLETION_NOTE");
        mockMvc.perform(patch("/api/v1/interviews/company/{id}/status", interviewId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(completeReq)))
                .andExpect(status().isOk());
        assertUserHasNotification(student1User.getId(), NotificationType.INTERVIEW_COMPLETED);

        // Mark app SELECTED -> APPLICATION_SELECTED
        updateApplicationStatus(companyToken, app1Id, ApplicationStatus.SELECTED, "CONFIDENTIAL_HIRING_NOTE", null);
        assertUserHasNotification(student1User.getId(), NotificationType.APPLICATION_SELECTED);
        assertUserHasNotification(adminUser.getId(), NotificationType.APPLICATION_SELECTED);

        // 4. Offer lifecycle: Draft withdrawal (student NOT notified) vs Release + Expiry + Accept
        // Create offer 1, leave DRAFT and withdraw -> student must NOT get OFFER_WITHDRAWN
        long draftOfferId = createDraftOffer(companyToken, app1Id, LocalDateTime.now().plusDays(10));
        mockMvc.perform(patch("/api/v1/offers/company/{id}/withdraw", draftOfferId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"CONFIDENTIAL_DRAFT_WITHDRAW\"}"))
                .andExpect(status().isOk());
        assertThat(notificationRepository.findAll().stream()
                .filter(n -> n.getRecipientUser().getId().equals(student1User.getId())
                        && n.getNotificationType() == NotificationType.OFFER_WITHDRAWN))
                .isEmpty();
        assertUserHasNotification(companyUser.getId(), NotificationType.OFFER_WITHDRAWN);

        // Setup additional drives for RELEASE->WITHDRAW (notifies student), RELEASE->REJECT, and RELEASE->EXPIRE + ACCEPT
        long driveWithdrawPendingId = createOpenDrive(adminToken, companyId, "Data Engineer");
        long appWithdrawPendingId = applyToDrive(student1Token, driveWithdrawPendingId);
        updateApplicationStatus(companyToken, appWithdrawPendingId, ApplicationStatus.UNDER_REVIEW, null, null);
        updateApplicationStatus(companyToken, appWithdrawPendingId, ApplicationStatus.SHORTLISTED, null, null);
        updateApplicationStatus(companyToken, appWithdrawPendingId, ApplicationStatus.SELECTED, null, null);

        long releasedToWithdrawId = createDraftOffer(companyToken, appWithdrawPendingId, LocalDateTime.now().plusDays(7));
        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", releasedToWithdrawId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/offers/company/{id}/withdraw", releasedToWithdrawId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isOk());
        assertUserHasNotification(student1User.getId(), NotificationType.OFFER_WITHDRAWN);

        long driveRejectOfferId = createOpenDrive(adminToken, companyId, "Cloud Architect");
        long appRejectOfferId = applyToDrive(student1Token, driveRejectOfferId);
        updateApplicationStatus(companyToken, appRejectOfferId, ApplicationStatus.UNDER_REVIEW, null, null);
        updateApplicationStatus(companyToken, appRejectOfferId, ApplicationStatus.SHORTLISTED, null, null);
        updateApplicationStatus(companyToken, appRejectOfferId, ApplicationStatus.SELECTED, null, null);

        long offerToRejectId = createDraftOffer(companyToken, appRejectOfferId, LocalDateTime.now().plusDays(7));
        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", offerToRejectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/offers/me/{id}/reject", offerToRejectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isOk());
        assertUserHasNotification(student1User.getId(), NotificationType.OFFER_REJECTED);
        assertUserHasNotification(companyUser.getId(), NotificationType.OFFER_REJECTED);

        // Setup another drive/application for student 1 to verify RELEASE -> EXPIRE and RELEASE -> ACCEPT
        long drive2Id = createOpenDrive(adminToken, companyId, "Platform Engineer");
        long app3Id = applyToDrive(student1Token, drive2Id);
        updateApplicationStatus(companyToken, app3Id, ApplicationStatus.UNDER_REVIEW, null, null);
        updateApplicationStatus(companyToken, app3Id, ApplicationStatus.SHORTLISTED, null, null);
        updateApplicationStatus(companyToken, app3Id, ApplicationStatus.SELECTED, null, null);

        long offerToExpireId = createDraftOffer(companyToken, app3Id, LocalDateTime.now().plusDays(7));
        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", offerToExpireId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isOk());
        assertUserHasNotification(student1User.getId(), NotificationType.OFFER_RELEASED);

        // Simulate overdue deadline in DB & run OfferExpiryScheduler -> OFFER_EXPIRED
        transactionTemplate.executeWithoutResult(status -> {
            Offer offer = offerRepository.findById(offerToExpireId).orElseThrow();
            offer.setOfferExpiryDate(LocalDateTime.now().minusMinutes(5));
            offerRepository.saveAndFlush(offer);
        });
        offerExpiryScheduler.expireOverdueOffers();
        assertUserHasNotification(student1User.getId(), NotificationType.OFFER_EXPIRED);
        assertUserHasNotification(companyUser.getId(), NotificationType.OFFER_EXPIRED);

        // Create third drive to test OFFER_ACCEPTED + unread management + no sensitive info leak
        long drive3Id = createOpenDrive(adminToken, companyId, "Systems Engineer");
        long app4Id = applyToDrive(student1Token, drive3Id);
        updateApplicationStatus(companyToken, app4Id, ApplicationStatus.UNDER_REVIEW, null, null);
        updateApplicationStatus(companyToken, app4Id, ApplicationStatus.SHORTLISTED, null, null);
        updateApplicationStatus(companyToken, app4Id, ApplicationStatus.SELECTED, null, null);

        long offerToAcceptId = createDraftOffer(companyToken, app4Id, LocalDateTime.now().plusDays(5));
        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", offerToAcceptId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isOk());

        StudentOfferDecisionRequest acceptReq = new StudentOfferDecisionRequest();
        acceptReq.setResponseRemarks("Excited to join!");
        mockMvc.perform(patch("/api/v1/offers/me/{id}/accept", offerToAcceptId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isOk());
        assertUserHasNotification(student1User.getId(), NotificationType.OFFER_ACCEPTED);
        assertUserHasNotification(companyUser.getId(), NotificationType.OFFER_ACCEPTED);

        // Verify none of student's notifications contain internal remarks
        List<Notification> studentNotifications = notificationRepository.findAll().stream()
                .filter(n -> n.getRecipientUser().getId().equals(student1User.getId()))
                .toList();
        assertThat(studentNotifications)
                .noneMatch(n -> n.getMessage().contains("CONFIDENTIAL") || n.getMessage().contains("TOP_SECRET"));

        // Verify REST endpoints: unread count, filter, mark read, cross-user 403, delete read
        MvcResult inboxRes = mockMvc.perform(get("/api/v1/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token)
                        .param("notificationType", "OFFER_ACCEPTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn();
        long acceptedNotifId = objectMapper.readTree(inboxRes.getResponse().getContentAsString())
                .path("data").path("content").get(0).path("id").asLong();

        mockMvc.perform(get("/api/v1/notifications/{id}", acceptedNotifId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/notifications/{id}/read", acceptedNotifId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));

        mockMvc.perform(delete("/api/v1/notifications/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + student1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affectedCount").value(1));
    }

    @Test
    void adminAnnouncements_andRollbackPlusDuplicatePreventionWorkSafely() throws Exception {
        String adminToken = createAdminAndLogin("ann.admin@college.edu");
        String studentToken = registerAndExtractToken("Aarav Mehta", "aarav.ann.cse27@jecrc.ac.in", UserRole.STUDENT);
        String companyToken = registerAndExtractToken("HR Lead", "hr@anncorp.com", UserRole.COMPANY);
        User studentUser = userRepository.findByEmail("aarav.ann.cse27@jecrc.ac.in").orElseThrow();
        User companyUser = userRepository.findByEmail("hr@anncorp.com").orElseThrow();

        // Admin sends role-based announcement to STUDENT and COMPANY
        CreateAnnouncementRequest req = CreateAnnouncementRequest.builder()
                .title("Annual Placement Fair")
                .message("All eligible candidates must register by Friday.")
                .notificationType(NotificationType.PLACEMENT_ANNOUNCEMENT)
                .recipientRoles(Set.of(UserRole.STUDENT, UserRole.COMPANY))
                .actionUrl("/announcements/fair")
                .build();

        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.recipientCount").value(2));

        assertUserHasNotification(studentUser.getId(), NotificationType.PLACEMENT_ANNOUNCEMENT);
        assertUserHasNotification(companyUser.getId(), NotificationType.PLACEMENT_ANNOUNCEMENT);

        // Non-admin cannot broadcast
        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/notifications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("recipientRole", "STUDENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // Rollback test: publish PlacementNotificationEvent inside failing transaction -> 0 notifications added
        long countBeforeRollback = notificationRepository.count();
        long companyId = setupVerifiedCompany(adminToken, companyToken, "Rollback Test Corp");
        setupVerifiedStudent(adminToken, studentToken, "23BCON990");
        long driveId = createOpenDrive(adminToken, companyId, "QA Engineer");
        long appId = applyToDrive(studentToken, driveId);
        Application app = transactionTemplate.execute(s -> {
            Application loaded = applicationRepository.findDetailedById(appId).orElseThrow();
            loaded.getStudent().getUser().getFullName();
            loaded.getStudent().getUser().getBranch();
            loaded.getDrive().getCompany().getUser().getFullName();
            return loaded;
        });

        long countBeforeSimulatedFailure = notificationRepository.count();
        PlacementNotificationEvent syntheticEvent = PlacementNotificationEvent.applicationStatusChanged(
                app, ApplicationStatus.SHORTLISTED
        );
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            eventPublisher.publishEvent(syntheticEvent);
            throw new IllegalStateException("Forced rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(notificationRepository.count()).isEqualTo(countBeforeSimulatedFailure);

        // Duplicate event prevention: invoking recordEventNotifications twice creates notifications only once
        var firstEmails = notificationService.recordEventNotifications(syntheticEvent);
        var secondEmails = notificationService.recordEventNotifications(syntheticEvent);
        // Student + Company + Super Admin all notified on SHORTLISTED
        assertThat(firstEmails).hasSize(3);
        assertThat(secondEmails).isEmpty();
        assertThat(notificationRepository.count()).isEqualTo(countBeforeSimulatedFailure + 3);
    }

    private void assertUserHasNotification(Long userId, NotificationType type) {
        List<Notification> matches = notificationRepository.findAll().stream()
                .filter(n -> n.getRecipientUser().getId().equals(userId) && n.getNotificationType() == type)
                .toList();
        assertThat(matches)
                .withFailMessage("Expected notification type %s for user %s", type, userId)
                .isNotEmpty();
    }

    private long setupVerifiedCompany(String adminToken, String companyToken, String name) throws Exception {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("HR Lead");
        recruiter.setDesignation("Talent Partner");
        recruiter.setEmail("lead@" + name.toLowerCase().replace(" ", "") + ".com");
        recruiter.setPhone("+919876543210");

        CompanyProfileRequest req = new CompanyProfileRequest();
        req.setCompanyName(name);
        req.setIndustry("Software");
        req.setLocation("Bengaluru");
        req.setCompanySize(CompanySize.MEDIUM_201_1000);
        req.setContactEmail("contact@" + name.toLowerCase().replace(" ", "") + ".com");
        req.setRecruiterInfo(recruiter);

        MvcResult created = mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        long companyId = extractId(created);

        CompanyVerificationRequest verify = new CompanyVerificationRequest();
        verify.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify)))
                .andExpect(status().isOk());
        return companyId;
    }

    private void setupVerifiedStudent(String adminToken, String studentToken, String enrollment) throws Exception {
        StudentProfileRequest profile = new StudentProfileRequest();
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.50"));
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);
        profile.setAcademicDetails(academic);

        MvcResult res = mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile)))
                .andExpect(status().isCreated())
                .andReturn();
        long studentId = extractId(res);

        UpdateSkillsRequest skills = new UpdateSkillsRequest();
        skills.setSkills(List.of("Java", "Spring Boot"));
        mockMvc.perform(patch("/api/v1/students/me/skills")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skills)))
                .andExpect(status().isOk());

        StudentVerificationRequest verify = new StudentVerificationRequest();
        verify.setVerificationStatus(VerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/students/{id}/verification", studentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify)))
                .andExpect(status().isOk());
    }

    private long createOpenDrive(String adminToken, long companyId, String title) throws Exception {
        LocalDateTime now = LocalDateTime.now();
        PlacementDriveRequest req = new PlacementDriveRequest();
        req.setCompanyId(companyId);
        req.setJobTitle(title);
        req.setJobDescription("Build resilient microservices.");
        req.setJobLocation("Bengaluru");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("18.00"));
        req.setMinCgpa(new BigDecimal("7.50"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(List.of("CSE", "IT", "ECE"));
        req.setEligibleGraduationYears(List.of(2027));
        req.setRequiredSkills(List.of("Java"));
        req.setVacancies(5);
        req.setApplicationOpeningDate(now.minusHours(2));
        req.setApplicationClosingDate(now.plusDays(10));
        req.setStatus(DriveStatus.OPEN);

        MvcResult res = mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return extractId(res);
    }

    private long applyToDrive(String studentToken, long driveId) throws Exception {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(driveId);
        MvcResult res = mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return extractId(res);
    }

    private void updateApplicationStatus(
            String companyToken,
            long appId,
            ApplicationStatus statusValue,
            String remarks,
            String rejectionReason
    ) throws Exception {
        UpdateApplicationStatusRequest req = new UpdateApplicationStatusRequest();
        req.setStatus(statusValue);
        req.setRemarks(remarks);
        req.setRejectionReason(rejectionReason);
        mockMvc.perform(patch("/api/v1/applications/company/{id}/status", appId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
    }

    private long createDraftOffer(String companyToken, long appId, LocalDateTime expiry) throws Exception {
        CreateOfferRequest req = new CreateOfferRequest();
        req.setApplicationId(appId);
        req.setJobTitle("Backend Engineer");
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setWorkLocation("Bengaluru");
        req.setCtcLpa(new BigDecimal("18.00"));
        req.setOfferExpiryDate(expiry);
        req.setExpectedJoiningDate(LocalDate.now().plusDays(45));
        req.setRecruiterRemarks("CONFIDENTIAL_OFFER_NOTE");

        MvcResult res = mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return extractId(res);
    }

    private String createAdminAndLogin(String email) throws Exception {
        transactionTemplate.executeWithoutResult(status -> {
            if (userRepository.findByEmail(email).isEmpty()) {
                User admin = new User();
                admin.setFullName("Placement Admin");
                admin.setEmail(email);
                admin.setPassword(passwordEncoder.encode("AdminPass@123"));
                admin.setRole(UserRole.SUPER_ADMIN);
                admin.setEnabled(true);
                userRepository.saveAndFlush(admin);
            }
        });
        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("AdminPass@123");
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }

    private String registerAndExtractToken(String fullName, String email, UserRole role) throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName(fullName);
        req.setEmail(email);
        req.setPassword("StrongPass@123");
        req.setRole(role);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        if (role == UserRole.STUDENT) {
            VerifyEmailRequest verifyReq = new VerifyEmailRequest();
            verifyReq.setEmail(email);
            verifyReq.setOtp(capturingTestMailSender.getLatestOtpFor(email));
            mockMvc.perform(post("/api/v1/auth/verify-email")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(verifyReq)))
                    .andExpect(status().isOk());
            LoginRequest login = new LoginRequest();
            login.setEmail(email);
            login.setPassword("StrongPass@123");
            res = mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(login)))
                    .andExpect(status().isOk())
                    .andReturn();
        }
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private long extractId(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
}
