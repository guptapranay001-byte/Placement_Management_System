package com.placement.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.application.service.ApplicationService;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.company.service.CompanyService;
import com.placement.interview.dto.InterviewFeedbackRequest;
import com.placement.interview.dto.ScheduleInterviewRequest;
import com.placement.interview.dto.UpdateInterviewRequest;
import com.placement.interview.dto.UpdateInterviewStatusRequest;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewRecommendation;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.interview.service.InterviewService;
import com.placement.notification.dto.CreateAnnouncementRequest;
import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.event.PlacementNotificationEvent;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.notification.service.NotificationService;
import com.placement.notification.service.PlacementNotificationListener;
import com.placement.offer.dto.CreateOfferRequest;
import com.placement.offer.entity.Offer;
import com.placement.offer.repository.OfferRepository;
import com.placement.offer.service.OfferService;
import com.placement.placement.dto.DriveStatusUpdateRequest;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.PlacementDriveService;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.StudentVerificationRequest;
import com.placement.student.dto.UpdateSkillsRequest;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import com.placement.student.service.StudentService;
import com.placement.support.CapturingTestMailSender;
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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class Pt017LifecycleNotificationsIntegrationTest {

    private static final String PASSWORD = "StrongPassword@123";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private PlacementNotificationListener notificationListener;
    @Autowired private NotificationService notificationService;
    @Autowired private CompanyService companyService;
    @Autowired private StudentService studentService;
    @Autowired private PlacementDriveService driveService;
    @Autowired private ApplicationService applicationService;
    @Autowired private InterviewService interviewService;
    @Autowired private OfferService offerService;
    @Autowired private CapturingTestMailSender mailSender;

    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationAnnouncementRepository announcementRepository;
    @Autowired private OfferRepository offerRepository;
    @Autowired private InterviewRepository interviewRepository;
    @Autowired private ApplicationRepository applicationRepository;
    @Autowired private PlacementDriveRepository driveRepository;
    @Autowired private ResumeRepository resumeRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private EmailVerificationOtpRepository emailVerificationOtpRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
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
        mailSender.clear();
    }

    @Test
    void allEightBranches_applicationInterviewOfferAndDriveEventsRouteStrictlyWithoutLeaks() {
        Fixture f = createFullEightBranchFixture();

        // 1. Create DRAFT drive -> zero notifications
        long draftDriveId = driveService.createDrive(buildDriveRequest(
                f.acmeCompanyId, "Platform SDE", List.of("CSE"), DriveStatus.DRAFT, LocalDateTime.now().plusDays(10)
        )).getId();
        assertThat(notificationRepository.count()).isZero();

        // 2. Open DRAFT drive -> eligible CSE student, Acme, CSE Branch Admin, Super Admin ONLY
        // Add ineligible CSE students (low CGPA, missing skill, unverified, placed) to confirm eligibility is never bypassed
        User lowCgpaCse = createUser("Low CGPA CSE", "low.pt017.cse27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        createStudent(superAdminId(f), lowCgpaCse.getId(), "CSE", "23BCON711", new BigDecimal("6.20"), List.of("Java"), VerificationStatus.VERIFIED, com.placement.student.entity.PlacementStatus.UNPLACED);
        User missingSkillCse = createUser("Missing Skill CSE", "noskill.pt017.cse27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        createStudent(superAdminId(f), missingSkillCse.getId(), "CSE", "23BCON712", new BigDecimal("8.80"), List.of("Python"), VerificationStatus.VERIFIED, com.placement.student.entity.PlacementStatus.UNPLACED);
        User unverifiedCse = createUser("Unverified CSE", "unver.pt017.cse27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        createStudent(superAdminId(f), unverifiedCse.getId(), "CSE", "23BCON713", new BigDecimal("8.80"), List.of("Java"), VerificationStatus.PENDING, com.placement.student.entity.PlacementStatus.UNPLACED);
        User placedCse = createUser("Placed CSE", "placed.pt017.cse27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        createStudent(superAdminId(f), placedCse.getId(), "CSE", "23BCON714", new BigDecimal("9.10"), List.of("Java"), VerificationStatus.VERIFIED, com.placement.student.entity.PlacementStatus.PLACED);

        // Misconfigured SUPER_ADMIN with a branch set must be excluded (matching AdminScopeResolver rules)
        User misconfiguredSuper = createUser("Misconfigured Super", "badsuper.pt017@jecrc.ac.in", UserRole.SUPER_ADMIN, Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);

        DriveStatusUpdateRequest openReq = new DriveStatusUpdateRequest();
        openReq.setStatus(DriveStatus.OPEN);
        driveService.updateDriveStatus(draftDriveId, openReq);

        List<Notification> openNotes = notificationsByEventKey("DRIVE:" + draftDriveId + ":OPENED");
        assertThat(recipientIds(openNotes)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.superAdmin.getId()
        );
        assertThat(recipientIds(openNotes)).doesNotContain(
                lowCgpaCse.getId(),
                missingSkillCse.getId(),
                unverifiedCse.getId(),
                placedCse.getId(),
                misconfiguredSuper.getId()
        );
        assertThat(openNotes)
                .extracting(Notification::getNotificationType)
                .containsOnly(NotificationType.PLACEMENT_ANNOUNCEMENT);
        assertNoLegacyActionUrls(openNotes);
        assertExcludedFromBranches(openNotes, f, Set.of(DepartmentBranch.CSE));

        // Editing an OPEN drive without a lifecycle status transition must NOT emit duplicate notifications
        long countBeforeEdit = notificationRepository.count();
        PlacementDriveRequest editOpenReq = buildDriveRequest(
                f.acmeCompanyId, "Platform SDE Updated", List.of("CSE"), DriveStatus.OPEN, LocalDateTime.now().plusDays(12)
        );
        driveService.updateDrive(draftDriveId, editOpenReq);
        assertThat(notificationRepository.count()).isEqualTo(countBeforeEdit);

        // 3. Directly create OPEN drive for CSAI + AIDS -> zero leakage to CSE or other 5 branches
        long csaiAidsDriveId = driveService.createDrive(buildDriveRequest(
                f.acmeCompanyId, "AI Systems Intern", List.of("CSAI", "AIDS"), DriveStatus.OPEN, LocalDateTime.now().plusDays(8)
        )).getId();
        List<Notification> aiOpenNotes = notificationsByEventKey("DRIVE:" + csaiAidsDriveId + ":OPENED");
        assertThat(recipientIds(aiOpenNotes)).containsExactlyInAnyOrder(
                f.csaiStudent.getId(),
                f.aidsStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSAI).getId(),
                f.branchAdmins.get(DepartmentBranch.AIDS).getId(),
                f.superAdmin.getId()
        );
        assertExcludedFromBranches(aiOpenNotes, f, Set.of(DepartmentBranch.CSAI, DepartmentBranch.AIDS));

        // 4. Close CSAI+AIDS drive manually -> Company, CSAI/AIDS Branch Admins, Super Admin ONLY
        DriveStatusUpdateRequest closeReq = new DriveStatusUpdateRequest();
        closeReq.setStatus(DriveStatus.CLOSED);
        driveService.updateDriveStatus(csaiAidsDriveId, closeReq);
        List<Notification> closeNotes = notificationsByEventKey("DRIVE:" + csaiAidsDriveId + ":CLOSED");
        assertThat(recipientIds(closeNotes)).containsExactlyInAnyOrder(
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSAI).getId(),
                f.branchAdmins.get(DepartmentBranch.AIDS).getId(),
                f.superAdmin.getId()
        );
        assertThat(closeNotes).extracting(Notification::getNotificationType)
                .containsOnly(NotificationType.SYSTEM_NOTIFICATION);

        // 5. CSE student applies -> SUBMITTED reaches student, Acme, CSE Branch Admin, Super Admin
        ApplyDriveRequest applyReq = new ApplyDriveRequest();
        applyReq.setDriveId(draftDriveId);
        long appId = applicationService.applyToDrive(f.cseStudent.getId(), applyReq).getId();
        List<Notification> submitted = notificationsByEventKey("APP:" + appId + ":SUBMITTED");
        assertThat(recipientIds(submitted)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.superAdmin.getId()
        );
        assertThat(submitted.stream()
                .filter(n -> n.getRecipientUser().getId().equals(f.acmeUser.getId()))
                .findFirst().orElseThrow().getActionUrl())
                .isEqualTo("/company/applicants?driveId=" + draftDriveId);
        assertNoLegacyActionUrls(submitted);

        // 6. Reviewer transitions UNDER_REVIEW -> SHORTLISTED -> SELECTED (verifying Company + Branch Admin + Super Admin)
        updateStatus(f.acmeUser.getId(), appId, ApplicationStatus.UNDER_REVIEW, null);
        updateStatus(f.acmeUser.getId(), appId, ApplicationStatus.SHORTLISTED, null);
        List<Notification> shortlisted = notificationsByEventKey("APP:" + appId + ":STATUS:SHORTLISTED");
        assertThat(recipientIds(shortlisted)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.superAdmin.getId()
        );
        assertExcludedFromBranches(shortlisted, f, Set.of(DepartmentBranch.CSE));

        // 7. Interview SCHEDULED, RESCHEDULED, NO_SHOW, COMPLETED, FEEDBACK OUTCOME (no confidential leak!)
        LocalDateTime slot = LocalDateTime.now().plusDays(2).withSecond(0).withNano(0);
        long noShowInterviewId = interviewService.scheduleInterviewByCompany(
                f.acmeUser.getId(), buildScheduleRequest(appId, 1, slot)
        ).getId();
        assertThat(recipientIds(notificationsByEventKey("INT:" + noShowInterviewId + ":SCHEDULED")))
                .containsExactlyInAnyOrder(
                        f.cseStudent.getId(),
                        f.acmeUser.getId(),
                        f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                        f.superAdmin.getId()
                );

        UpdateInterviewRequest resched = new UpdateInterviewRequest();
        resched.setRoundName("Round 1");
        resched.setRoundNumber(1);
        resched.setInterviewType(InterviewType.TECHNICAL);
        resched.setInterviewMode(InterviewMode.ONLINE);
        resched.setScheduledAt(slot.plusHours(3));
        resched.setDurationMinutes(60);
        resched.setMeetingLink("https://meet.example.com/pt017-r1");
        resched.setInterviewerName("Panelist");
        resched.setInterviewerEmail("secret.panel@acme.com");
        interviewService.updateInterviewByCompany(f.acmeUser.getId(), noShowInterviewId, resched);

        UpdateInterviewStatusRequest noShowReq = new UpdateInterviewStatusRequest();
        noShowReq.setStatus(InterviewStatus.NO_SHOW);
        noShowReq.setInternalRemarks("TOP_SECRET_NO_SHOW_NOTE");
        interviewService.updateInterviewStatusByCompany(f.acmeUser.getId(), noShowInterviewId, noShowReq);

        List<Notification> noShowNotes = notificationsByEventKey("INT:" + noShowInterviewId + ":NO_SHOW");
        assertThat(recipientIds(noShowNotes)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.superAdmin.getId()
        );
        assertThat(noShowNotes)
                .noneMatch(n -> n.getMessage().contains("TOP_SECRET_NO_SHOW_NOTE"))
                .extracting(Notification::getNotificationType)
                .containsOnly(NotificationType.SYSTEM_NOTIFICATION);

        // Schedule Round 2 -> COMPLETE -> submit confidential feedback -> identical retry deduplicated
        long round2Id = interviewService.scheduleInterviewByCompany(
                f.acmeUser.getId(), buildScheduleRequest(appId, 2, slot.plusDays(1))
        ).getId();
        UpdateInterviewStatusRequest completeReq = new UpdateInterviewStatusRequest();
        completeReq.setStatus(InterviewStatus.COMPLETED);
        interviewService.updateInterviewStatusByCompany(f.acmeUser.getId(), round2Id, completeReq);

        InterviewFeedbackRequest feedback = new InterviewFeedbackRequest();
        feedback.setTechnicalRating(9);
        feedback.setCommunicationRating(8);
        feedback.setProblemSolvingRating(9);
        feedback.setOverallScore(new BigDecimal("88.50"));
        feedback.setStrengths("CONFIDENTIAL_STRENGTH_TOKEN");
        feedback.setAreasOfImprovement("CONFIDENTIAL_GAP_TOKEN");
        feedback.setInterviewRemarks("CONFIDENTIAL_REMARK_TOKEN");
        feedback.setRecommendation(InterviewRecommendation.STRONG_HIRE);
        interviewService.submitFeedbackByCompany(f.acmeUser.getId(), round2Id, feedback);

        long countAfterFirstFeedback = notificationRepository.count();
        // Identical retry must NOT create duplicate notifications
        interviewService.submitFeedbackByCompany(f.acmeUser.getId(), round2Id, feedback);
        assertThat(notificationRepository.count()).isEqualTo(countAfterFirstFeedback);

        List<Notification> outcomeNotes = notificationRepository.findAll().stream()
                .filter(n -> n.getEventKey() != null && n.getEventKey().startsWith("INT:" + round2Id + ":OUTCOME:"))
                .toList();
        assertThat(recipientIds(outcomeNotes)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.superAdmin.getId()
        );
        assertThat(outcomeNotes).noneMatch(n ->
                n.getMessage().contains("88.50")
                        || n.getMessage().contains("CONFIDENTIAL_")
                        || n.getMessage().contains("STRONG_HIRE")
                        || n.getMessage().contains("secret.panel@acme.com")
        );
        assertNoLegacyActionUrls(outcomeNotes);

        // 8. Select + Release Offer -> Branch Admin (CSE only) + Super Admin + Student + Acme
        updateStatus(f.acmeUser.getId(), appId, ApplicationStatus.SELECTED, null);
        List<Notification> selected = notificationsByEventKey("APP:" + appId + ":STATUS:SELECTED");
        assertThat(recipientIds(selected)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.superAdmin.getId()
        );

        CreateOfferRequest offerReq = new CreateOfferRequest();
        offerReq.setApplicationId(appId);
        offerReq.setJobTitle("Platform SDE");
        offerReq.setEmploymentType(EmploymentType.FULL_TIME);
        offerReq.setWorkLocation("Bengaluru");
        offerReq.setCtcLpa(new BigDecimal("20.00"));
        offerReq.setOfferExpiryDate(LocalDateTime.now().plusDays(7));
        offerReq.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        long offerId = offerService.createOfferByCompany(f.acmeUser.getId(), offerReq).getId();
        offerService.releaseOfferByCompany(f.acmeUser.getId(), offerId);

        List<Notification> released = notificationsByEventKey("OFFER:" + offerId + ":RELEASED");
        assertThat(recipientIds(released)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.superAdmin.getId()
        );
        assertNoLegacyActionUrls(released);

        // 9. Reject application on a second student (no rejection reason leaked)
        long cseRejectDriveId = driveService.createDrive(buildDriveRequest(
                f.otherCompanyId, "Security Engineer", List.of("CSE"), DriveStatus.OPEN, LocalDateTime.now().plusDays(9)
        )).getId();
        ApplyDriveRequest rejectApply = new ApplyDriveRequest();
        rejectApply.setDriveId(cseRejectDriveId);
        long rejectAppId = applicationService.applyToDrive(f.cseStudent.getId(), rejectApply).getId();
        updateStatus(f.otherUser.getId(), rejectAppId, ApplicationStatus.UNDER_REVIEW, null);
        updateStatus(f.otherUser.getId(), rejectAppId, ApplicationStatus.REJECTED, "SECRET_REJECTION_CAUSE");

        List<Notification> rejected = notificationsByEventKey("APP:" + rejectAppId + ":STATUS:REJECTED");
        assertThat(recipientIds(rejected)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.otherUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.superAdmin.getId()
        );
        assertThat(rejected).noneMatch(n -> n.getMessage().contains("SECRET_REJECTION_CAUSE"));

        // 10. Cancel drive with zero applicants -> drive-level cancellation still notifies Company, Branch Admin, Super Admin
        long emptyCancelDriveId = driveService.createDrive(buildDriveRequest(
                f.otherCompanyId, "DevOps Engineer", List.of("ECE"), DriveStatus.OPEN, LocalDateTime.now().plusDays(6)
        )).getId();
        DriveStatusUpdateRequest cancelReq = new DriveStatusUpdateRequest();
        cancelReq.setStatus(DriveStatus.CANCELLED);
        driveService.updateDriveStatus(emptyCancelDriveId, cancelReq);

        List<Notification> cancelledDriveNotes = notificationsByEventKey("DRIVE:" + emptyCancelDriveId + ":CANCELLED");
        assertThat(recipientIds(cancelledDriveNotes)).containsExactlyInAnyOrder(
                f.otherUser.getId(),
                f.branchAdmins.get(DepartmentBranch.ECE).getId(),
                f.superAdmin.getId()
        );
        assertExcludedFromBranches(cancelledDriveNotes, f, Set.of(DepartmentBranch.ECE));
    }

    @Test
    void concurrentExpiryClosureAndListenerRetries_neverDuplicateOrDropRecipients() throws Exception {
        Fixture f = createFullEightBranchFixture();

        long expiringDriveId = driveService.createDrive(buildDriveRequest(
                f.acmeCompanyId, "Expiring Backend Role", List.of("CSE", "IT"), DriveStatus.OPEN, LocalDateTime.now().plusDays(2)
        )).getId();
        transactionTemplate.executeWithoutResult(status -> {
            PlacementDrive drive = driveRepository.findById(expiringDriveId).orElseThrow();
            drive.setApplicationClosingDate(LocalDateTime.now().minusMinutes(5));
            driveRepository.saveAndFlush(drive);
        });
        notificationRepository.deleteAllInBatch();

        // Two concurrent expiry closure runs -> exactly one closes the drive and publishes one DRIVE:CLOSED event set
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<Integer>> closureFutures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            closureFutures.add(pool.submit(() -> {
                startLatch.await(5, TimeUnit.SECONDS);
                return driveService.closeExpiredOpenDrives();
            }));
        }
        startLatch.countDown();
        int totalClosed = 0;
        for (Future<Integer> future : closureFutures) {
            totalClosed += future.get(10, TimeUnit.SECONDS);
        }
        assertThat(totalClosed).isEqualTo(1);
        assertThat(driveRepository.findById(expiringDriveId).orElseThrow().getStatus()).isEqualTo(DriveStatus.CLOSED);

        List<Notification> closedNotes = notificationsByEventKey("DRIVE:" + expiringDriveId + ":CLOSED");
        assertThat(recipientIds(closedNotes)).containsExactlyInAnyOrder(
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.branchAdmins.get(DepartmentBranch.IT).getId(),
                f.superAdmin.getId()
        );

        // Concurrent direct listener delivery of the exact same event -> zero exceptions, zero duplicates
        PlacementDrive reloaded = transactionTemplate.execute(status -> {
            PlacementDrive d = driveRepository.findDetailedById(expiringDriveId).orElseThrow();
            d.getEligibleBranches().size();
            return d;
        });
        PlacementNotificationEvent openedEvent = PlacementNotificationEvent.driveOpened(reloaded, List.of(f.cseStudent));
        CountDownLatch eventLatch = new CountDownLatch(1);
        List<Future<?>> listenerFutures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            listenerFutures.add(pool.submit(() -> {
                eventLatch.await(5, TimeUnit.SECONDS);
                notificationListener.handlePlacementEvent(openedEvent);
                return null;
            }));
        }
        eventLatch.countDown();
        for (Future<?> future : listenerFutures) {
            future.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        List<Notification> openedNotes = notificationsByEventKey("DRIVE:" + expiringDriveId + ":OPENED");
        assertThat(recipientIds(openedNotes)).containsExactlyInAnyOrder(
                f.cseStudent.getId(),
                f.acmeUser.getId(),
                f.branchAdmins.get(DepartmentBranch.CSE).getId(),
                f.branchAdmins.get(DepartmentBranch.IT).getId(),
                f.superAdmin.getId()
        );

        // Rollback emits zero notifications
        long beforeRollback = notificationRepository.count();
        PlacementNotificationEvent rollbackEvent = PlacementNotificationEvent.driveCancelled(reloaded);
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            eventPublisher.publishEvent(rollbackEvent);
            throw new IllegalStateException("Forced rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(notificationRepository.count()).isEqualTo(beforeRollback);
    }

    @Test
    void branchAnnouncementAndReadUnreadHistory_enforceRoleAndBranchIsolation() throws Exception {
        Fixture f = createFullEightBranchFixture();

        CreateAnnouncementRequest announcementReq = CreateAnnouncementRequest.builder()
                .title("CSE Pre-Placement Talk")
                .message("Venue: Auditorium A, 10 AM.")
                .notificationType(NotificationType.GENERAL_ANNOUNCEMENT)
                .recipientRoles(Set.of(UserRole.STUDENT))
                .actionUrl("/student/drives")
                .build();
        notificationService.createAnnouncement(f.branchAdmins.get(DepartmentBranch.CSE).getId(), announcementReq);

        List<Notification> allNotes = notificationRepository.findAll();
        assertThat(recipientIds(allNotes)).containsExactly(f.cseStudent.getId());

        // Cross-branch students (CSAI and AIDS) receive zero notifications from CSE announcement
        assertThat(recipientIds(allNotes)).doesNotContain(f.csaiStudent.getId(), f.aidsStudent.getId());

        String cseStudentToken = login(f.cseStudent.getEmail());
        String csaiStudentToken = login(f.csaiStudent.getEmail());
        String cseAdminToken = login(f.branchAdmins.get(DepartmentBranch.CSE).getEmail());
        String csaiAdminToken = login(f.branchAdmins.get(DepartmentBranch.CSAI).getEmail());

        long notifId = allNotes.getFirst().getId();

        // Cross-branch student cannot read CSE student's notification
        mockMvc.perform(get("/api/v1/notifications/{id}", notifId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiStudentToken))
                .andExpect(status().isForbidden());

        // Cross-branch admin cannot view CSE student's inbox notification directly
        mockMvc.perform(get("/api/v1/notifications/{id}", notifId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiAdminToken))
                .andExpect(status().isForbidden());

        // CSE student sees unread count 1, marks as read -> unread count 0
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));

        mockMvc.perform(patch("/api/v1/notifications/{id}/read", notifId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));

        // Branch Admin can still see own branch announcements, never global admin notification log
        mockMvc.perform(get("/api/v1/notifications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isForbidden());
    }

    private Fixture createFullEightBranchFixture() {
        User superAdmin = createUser("Super Admin", "super.pt017@jecrc.ac.in", UserRole.SUPER_ADMIN, null, null);
        Map<DepartmentBranch, User> branchAdmins = new EnumMap<>(DepartmentBranch.class);
        for (DepartmentBranch branch : DepartmentBranch.values()) {
            String code = branch.getCode().toLowerCase();
            User admin = createUser(
                    branch.getCode() + " Admin",
                    "ba." + code + ".pt017@jecrc.ac.in",
                    UserRole.BRANCH_ADMIN,
                    Institution.JECRC_FOUNDATION,
                    branch
            );
            branchAdmins.put(branch, admin);
        }

        User acmeUser = createUser("Acme HR", "hr@acme-pt017.com", UserRole.COMPANY, null, null);
        long acmeCompanyId = createVerifiedCompany(superAdmin.getId(), acmeUser.getId(), "Acme PT017");

        User otherUser = createUser("Other HR", "hr@other-pt017.com", UserRole.COMPANY, null, null);
        long otherCompanyId = createVerifiedCompany(superAdmin.getId(), otherUser.getId(), "Other PT017");

        User cseStudent = createUser("CSE Student", "cse.pt017.cse27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        createVerifiedStudent(superAdmin.getId(), cseStudent.getId(), "CSE", "23BCON701");

        User csaiStudent = createUser("CSAI Student", "csai.pt017.csai27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.CSAI);
        createVerifiedStudent(superAdmin.getId(), csaiStudent.getId(), "CSAI", "23BCON702");

        User aidsStudent = createUser("AIDS Student", "aids.pt017.aids27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.AIDS);
        createVerifiedStudent(superAdmin.getId(), aidsStudent.getId(), "AIDS", "23BCON703");

        return new Fixture(superAdmin, branchAdmins, acmeUser, acmeCompanyId, otherUser, otherCompanyId, cseStudent, csaiStudent, aidsStudent);
    }

    private User createUser(String name, String email, UserRole role, Institution institution, DepartmentBranch branch) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(PASSWORD));
        u.setRole(role);
        u.setInstitution(institution);
        u.setBranch(branch);
        u.setEnabled(true);
        return userRepository.saveAndFlush(u);
    }

    private long createVerifiedCompany(Long adminUserId, Long companyUserId, String name) {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("Recruiter Lead");
        recruiter.setDesignation("Manager");
        recruiter.setEmail("lead@" + name.toLowerCase().replace(" ", "") + ".com");
        recruiter.setPhone("+919876543210");

        CompanyProfileRequest req = new CompanyProfileRequest();
        req.setCompanyName(name);
        req.setIndustry("Software");
        req.setLocation("Jaipur");
        req.setCompanySize(CompanySize.MEDIUM_201_1000);
        req.setContactEmail("contact@" + name.toLowerCase().replace(" ", "") + ".com");
        req.setRecruiterInfo(recruiter);

        long companyId = companyService.createOwnProfile(companyUserId, req).getId();
        CompanyVerificationRequest verify = new CompanyVerificationRequest();
        verify.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        companyService.updateVerificationStatus(companyId, adminUserId, verify);
        return companyId;
    }

    private void createVerifiedStudent(Long adminUserId, Long studentUserId, String branch, String enrollment) {
        createStudent(
                adminUserId,
                studentUserId,
                branch,
                enrollment,
                new BigDecimal("8.60"),
                List.of("Java", "Spring Boot"),
                VerificationStatus.VERIFIED,
                com.placement.student.entity.PlacementStatus.UNPLACED
        );
    }

    private void createStudent(
            Long adminUserId,
            Long studentUserId,
            String branch,
            String enrollment,
            BigDecimal cgpa,
            List<String> skillsList,
            VerificationStatus verificationStatus,
            com.placement.student.entity.PlacementStatus placementStatus
    ) {
        StudentProfileRequest profile = new StudentProfileRequest();
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC Foundation");
        academic.setCourse("B.Tech");
        academic.setBranch(branch);
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(cgpa);
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);
        profile.setAcademicDetails(academic);

        long studentId = studentService.createOwnProfile(studentUserId, profile).getId();

        UpdateSkillsRequest skills = new UpdateSkillsRequest();
        skills.setSkills(skillsList);
        studentService.updateOwnSkills(studentUserId, skills);

        if (verificationStatus != VerificationStatus.PENDING) {
            StudentVerificationRequest verify = new StudentVerificationRequest();
            verify.setVerificationStatus(verificationStatus);
            studentService.updateVerificationStatus(adminUserId, studentId, verify);
        }
        if (placementStatus != com.placement.student.entity.PlacementStatus.UNPLACED) {
            com.placement.student.dto.StudentPlacementStatusRequest psReq = new com.placement.student.dto.StudentPlacementStatusRequest();
            psReq.setPlacementStatus(placementStatus);
            studentService.updatePlacementStatus(adminUserId, studentId, psReq);
        }
    }

    private Long superAdminId(Fixture f) {
        return f.superAdmin.getId();
    }

    private PlacementDriveRequest buildDriveRequest(
            long companyId,
            String title,
            List<String> branches,
            DriveStatus status,
            LocalDateTime closing
    ) {
        PlacementDriveRequest req = new PlacementDriveRequest();
        req.setCompanyId(companyId);
        req.setJobTitle(title);
        req.setJobDescription("Engineering placement opportunity.");
        req.setJobLocation("Bengaluru");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("18.00"));
        req.setMinCgpa(new BigDecimal("7.50"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(branches);
        req.setEligibleGraduationYears(List.of(2027));
        req.setRequiredSkills(List.of("Java"));
        req.setVacancies(5);
        req.setApplicationOpeningDate(LocalDateTime.now().minusHours(2));
        req.setApplicationClosingDate(closing);
        req.setStatus(status);
        return req;
    }

    private ScheduleInterviewRequest buildScheduleRequest(long appId, int roundNumber, LocalDateTime scheduledAt) {
        ScheduleInterviewRequest req = new ScheduleInterviewRequest();
        req.setApplicationId(appId);
        req.setRoundName("Round " + roundNumber);
        req.setRoundNumber(roundNumber);
        req.setInterviewType(InterviewType.TECHNICAL);
        req.setInterviewMode(InterviewMode.ONLINE);
        req.setScheduledAt(scheduledAt);
        req.setDurationMinutes(45);
        req.setMeetingLink("https://meet.example.com/pt017-round-" + roundNumber);
        req.setInterviewerName("Panelist");
        req.setInterviewerEmail("secret.panel@acme.com");
        return req;
    }

    private void updateStatus(Long companyUserId, Long appId, ApplicationStatus status, String rejectionReason) {
        UpdateApplicationStatusRequest req = new UpdateApplicationStatusRequest();
        req.setStatus(status);
        req.setRejectionReason(rejectionReason);
        applicationService.updateApplicationStatusByCompany(companyUserId, appId, req);
    }

    private List<Notification> notificationsByEventKey(String eventKey) {
        return notificationRepository.findAll().stream()
                .filter(n -> eventKey.equals(n.getEventKey()))
                .toList();
    }

    private List<Long> recipientIds(List<Notification> notifications) {
        return notifications.stream()
                .map(n -> n.getRecipientUser().getId())
                .toList();
    }

    private void assertExcludedFromBranches(List<Notification> notes, Fixture f, Set<DepartmentBranch> allowedBranches) {
        List<Long> ids = recipientIds(notes);
        for (DepartmentBranch branch : DepartmentBranch.values()) {
            if (!allowedBranches.contains(branch)) {
                assertThat(ids).doesNotContain(f.branchAdmins.get(branch).getId());
            }
        }
    }

    private void assertNoLegacyActionUrls(List<Notification> notes) {
        for (Notification note : notes) {
            String url = note.getActionUrl();
            if (url == null) continue;
            assertThat(url).doesNotStartWith("/company/applications");
            assertThat(url).doesNotMatch("^/(student|admin|company)/(applications|interviews|offers)/\\d+$");
        }
    }

    private String login(String email) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(PASSWORD);
        MvcResult res = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private record Fixture(
            User superAdmin,
            Map<DepartmentBranch, User> branchAdmins,
            User acmeUser,
            long acmeCompanyId,
            User otherUser,
            long otherCompanyId,
            User cseStudent,
            User csaiStudent,
            User aidsStudent
    ) {}
}
