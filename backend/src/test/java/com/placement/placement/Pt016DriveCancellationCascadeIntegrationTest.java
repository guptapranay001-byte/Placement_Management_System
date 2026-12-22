package com.placement.placement;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.dto.MarkAttendanceRequest;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.dto.ScheduleInterviewRequest;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.dto.CreateOfferRequest;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.dto.DriveStatusUpdateRequest;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.PlacementDriveService;
import com.placement.resume.repository.ResumeRepository;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class Pt016DriveCancellationCascadeIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private PlacementDriveService driveService;

    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationAnnouncementRepository announcementRepository;
    @Autowired private OfferRepository offerRepository;
    @Autowired private InterviewRepository interviewRepository;
    @Autowired private ApplicationRepository applicationRepository;
    @Autowired private ResumeRepository resumeRepository;
    @Autowired private PlacementDriveRepository driveRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private EmailVerificationOtpRepository otpRepository;
    @Autowired private UserRepository userRepository;

    private User superAdmin;
    private User branchAdmin;
    private User companyUser;
    private Company company;
    private Student studentA;
    private Student studentB;
    private String superToken;
    private String branchToken;
    private String companyToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        cleanDb();
        superAdmin = saveUser("Super Admin", "super.pt016@jecrc.ac.in", UserRole.SUPER_ADMIN, null);
        branchAdmin = saveUser("Branch Admin", "branch.cse.pt016@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.CSE);
        companyUser = saveUser("Acme HR", "hr@acme-pt016.com", UserRole.COMPANY, null);
        company = saveCompany(companyUser, "Acme PT016");
        studentA = saveStudent("Student A", "a.cse27.pt016@jecrc.ac.in", "23PT016A", DepartmentBranch.CSE);
        studentB = saveStudent("Student B", "b.it27.pt016@jecrc.ac.in", "23PT016B", DepartmentBranch.IT);

        superToken = jwtService.generateAccessToken(UserPrincipal.from(superAdmin));
        branchToken = jwtService.generateAccessToken(UserPrincipal.from(branchAdmin));
        companyToken = jwtService.generateAccessToken(UserPrincipal.from(companyUser));
        studentToken = jwtService.generateAccessToken(UserPrincipal.from(studentA.getUser()));
    }

    @AfterEach
    void cleanDb() {
        attendanceRepository.deleteAllInBatch();
        notificationRepository.deleteAllInBatch();
        announcementRepository.deleteAllInBatch();
        offerRepository.deleteAllInBatch();
        interviewRepository.deleteAllInBatch();
        applicationRepository.deleteAllInBatch();
        resumeRepository.deleteAllInBatch();
        driveRepository.deleteAll();
        companyRepository.deleteAllInBatch();
        studentRepository.deleteAll();
        refreshTokenRepository.deleteAllInBatch();
        otpRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void cancelDriveViaStatusPatch_cascadesActiveApplicationsInterviewsAndOffers_preservesTerminalsAndAnalytics() throws Exception {
        PlacementDrive drive = saveDrive(DriveStatus.OPEN);

        Application appA = saveApp(studentA, drive, ApplicationStatus.SELECTED); // pending live offer -> withdrawn -> app CANCELLED
        Application appB = saveApp(studentB, drive, ApplicationStatus.SHORTLISTED); // overdue pending offer -> preserved -> app CANCELLED
        Application appDraftOffer = saveApp(saveStudent("Student C", "c.cse27.pt016@jecrc.ac.in", "23PT016C", DepartmentBranch.CSE), drive, ApplicationStatus.SELECTED);
        Application appAccepted = saveApp(saveStudent("Student D", "d.cse27.pt016@jecrc.ac.in", "23PT016D", DepartmentBranch.CSE), drive, ApplicationStatus.SELECTED);
        Application appRejectedOffer = saveApp(saveStudent("Student E", "e.cse27.pt016@jecrc.ac.in", "23PT016E", DepartmentBranch.CSE), drive, ApplicationStatus.SELECTED);
        Application appExpiredOffer = saveApp(saveStudent("Student F", "f.cse27.pt016@jecrc.ac.in", "23PT016F", DepartmentBranch.CSE), drive, ApplicationStatus.SELECTED);
        Application appWithdrawnOffer = saveApp(saveStudent("Student G", "g.cse27.pt016@jecrc.ac.in", "23PT016G", DepartmentBranch.CSE), drive, ApplicationStatus.SELECTED);
        Application appApplied = saveApp(saveStudent("Student H", "h.cse27.pt016@jecrc.ac.in", "23PT016H", DepartmentBranch.CSE), drive, ApplicationStatus.APPLIED);
        Application appUnderReview = saveApp(saveStudent("Student I", "i.cse27.pt016@jecrc.ac.in", "23PT016I", DepartmentBranch.CSE), drive, ApplicationStatus.UNDER_REVIEW);
        Application appAlreadyRejected = saveApp(saveStudent("Student J", "j.cse27.pt016@jecrc.ac.in", "23PT016J", DepartmentBranch.CSE), drive, ApplicationStatus.REJECTED);
        Application appAlreadyWithdrawn = saveApp(saveStudent("Student K", "k.cse27.pt016@jecrc.ac.in", "23PT016K", DepartmentBranch.CSE), drive, ApplicationStatus.WITHDRAWN);

        Interview scheduled = saveInterview(appA, "Round 1", 1, InterviewStatus.SCHEDULED);
        Interview rescheduled = saveInterview(appA, "Round 2", 2, InterviewStatus.RESCHEDULED);
        Interview completed = saveInterview(appA, "Round 3", 3, InterviewStatus.COMPLETED);
        Interview alreadyCancelled = saveInterview(appB, "Round 1", 1, InterviewStatus.CANCELLED);
        Interview noShow = saveInterview(appB, "Round 2", 2, InterviewStatus.NO_SHOW);

        Offer pendingLive = saveOffer(appA, OfferStatus.PENDING, LocalDateTime.now().plusDays(5));
        Offer pendingOverdue = saveOffer(appB, OfferStatus.PENDING, LocalDateTime.now().minusDays(1));
        Offer draftOffer = saveOffer(appDraftOffer, OfferStatus.DRAFT, LocalDateTime.now().plusDays(5));
        Offer acceptedOffer = saveOffer(appAccepted, OfferStatus.ACCEPTED, LocalDateTime.now().plusDays(5));
        Offer rejectedOffer = saveOffer(appRejectedOffer, OfferStatus.REJECTED, LocalDateTime.now().plusDays(5));
        Offer expiredOffer = saveOffer(appExpiredOffer, OfferStatus.EXPIRED, LocalDateTime.now().minusDays(2));
        Offer withdrawnOffer = saveOffer(appWithdrawnOffer, OfferStatus.WITHDRAWN, LocalDateTime.now().plusDays(5));

        notificationRepository.deleteAllInBatch();

        DriveStatusUpdateRequest cancelReq = new DriveStatusUpdateRequest();
        cancelReq.setStatus(DriveStatus.CANCELLED);

        // Non-SUPER_ADMIN cannot cancel
        for (String token : List.of(branchToken, companyToken, studentToken)) {
            mockMvc.perform(patch("/api/v1/drives/{id}/status", drive.getId())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(cancelReq)))
                    .andExpect(status().isForbidden());
        }

        // SUPER_ADMIN cancels drive
        mockMvc.perform(patch("/api/v1/drives/{id}/status", drive.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // Interviews
        assertThat(interviewRepository.findById(scheduled.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.CANCELLED);
        assertThat(interviewRepository.findById(rescheduled.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.CANCELLED);
        assertThat(interviewRepository.findById(completed.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.COMPLETED);
        assertThat(interviewRepository.findById(alreadyCancelled.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.CANCELLED);
        assertThat(interviewRepository.findById(noShow.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.NO_SHOW);

        // Offers
        Offer refreshedPending = offerRepository.findById(pendingLive.getId()).orElseThrow();
        assertThat(refreshedPending.getStatus()).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(refreshedPending.getWithdrawnAt()).isNotNull();
        assertThat(offerRepository.findById(pendingOverdue.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.PENDING);
        assertThat(offerRepository.findById(draftOffer.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.DRAFT);
        assertThat(offerRepository.findById(acceptedOffer.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.ACCEPTED);
        assertThat(offerRepository.findById(rejectedOffer.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.REJECTED);
        assertThat(offerRepository.findById(expiredOffer.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.EXPIRED);
        assertThat(offerRepository.findById(withdrawnOffer.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.WITHDRAWN);

        // Applications: 8 active/unaccepted cancelled; 3 terminal (ACCEPTED offer, REJECTED, WITHDRAWN) preserved
        for (Application app : List.of(appA, appB, appDraftOffer, appRejectedOffer, appExpiredOffer, appWithdrawnOffer, appApplied, appUnderReview)) {
            assertThat(applicationRepository.findById(app.getId()).orElseThrow().getStatus())
                    .isEqualTo(ApplicationStatus.CANCELLED);
        }
        assertThat(applicationRepository.findById(appAccepted.getId()).orElseThrow().getStatus()).isEqualTo(ApplicationStatus.SELECTED);
        assertThat(applicationRepository.findById(appAlreadyRejected.getId()).orElseThrow().getStatus()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(applicationRepository.findById(appAlreadyWithdrawn.getId()).orElseThrow().getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);

        // Zero records deleted
        assertThat(applicationRepository.count()).isEqualTo(11);
        assertThat(interviewRepository.count()).isEqualTo(5);
        assertThat(offerRepository.count()).isEqualTo(7);

        // Notifications emitted cleanly with no false events for preserved rows
        long cancelNotificationsCount = notificationRepository.count();
        assertThat(notificationRepository.findAll())
                .extracting(n -> n.getNotificationType())
                .containsOnly(
                        NotificationType.INTERVIEW_CANCELLED,
                        NotificationType.OFFER_WITHDRAWN,
                        NotificationType.SYSTEM_NOTIFICATION
                );
        assertThat(notificationRepository.findAll())
                .extracting(n -> n.getEventKey())
                .contains(
                        "DRIVE:" + drive.getId() + ":CANCELLED",
                        "APP:" + appA.getId() + ":STATUS:CANCELLED",
                        "APP:" + appApplied.getId() + ":STATUS:CANCELLED",
                        "INT:" + scheduled.getId() + ":CANCELLED",
                        "INT:" + rescheduled.getId() + ":CANCELLED",
                        "OFFER:" + pendingLive.getId() + ":WITHDRAWN"
                )
                .doesNotContain(
                        "APP:" + appAccepted.getId() + ":STATUS:CANCELLED",
                        "APP:" + appAlreadyRejected.getId() + ":STATUS:CANCELLED",
                        "APP:" + appAlreadyWithdrawn.getId() + ":STATUS:CANCELLED",
                        "INT:" + alreadyCancelled.getId() + ":CANCELLED",
                        "OFFER:" + pendingOverdue.getId() + ":WITHDRAWN",
                        "OFFER:" + draftOffer.getId() + ":WITHDRAWN"
                );

        // Analytics & dashboards reflect exact CANCELLED counts (8 cancelled, 1 selected, 1 rejected, 1 withdrawn)
        mockMvc.perform(get("/api/v1/analytics/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalApplications").value(11))
                .andExpect(jsonPath("$.data.cancelled").value(8))
                .andExpect(jsonPath("$.data.selected").value(1))
                .andExpect(jsonPath("$.data.rejected").value(1))
                .andExpect(jsonPath("$.data.withdrawn").value(1))
                .andExpect(jsonPath("$.data.companyBreakdown[0].cancelled").value(8));

        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applicationStatistics.totalApplications").value(11))
                .andExpect(jsonPath("$.data.applicationStatistics.cancelled").value(8));

        mockMvc.perform(get("/api/v1/dashboard/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applications.cancelled").value(8));

        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applications.cancelled").value(1));

        // Attendance summary excludes REJECTED, WITHDRAWN, and CANCELLED (leaves only 1 ACCEPTED SELECTED row)
        mockMvc.perform(get("/api/v1/attendance/drives/{driveId}/summary", drive.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalApplicants").value(1));

        // Duplicate cancellation is idempotent with zero duplicate notifications
        mockMvc.perform(patch("/api/v1/drives/{id}/status", drive.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        assertThat(notificationRepository.count()).isEqualTo(cancelNotificationsCount);
    }

    @Test
    void cancelledApplication_isBlockedFromReviewerTransitionsWithdrawInterviewOfferAndAttendance() throws Exception {
        PlacementDrive openDrive = saveDrive(DriveStatus.OPEN);
        Application cancelledApp = saveApp(studentA, openDrive, ApplicationStatus.CANCELLED);
        Application appliedApp = saveApp(studentB, openDrive, ApplicationStatus.APPLIED);

        // Reviewer cannot transition out of CANCELLED
        UpdateApplicationStatusRequest reviewReq = new UpdateApplicationStatusRequest();
        reviewReq.setStatus(ApplicationStatus.UNDER_REVIEW);
        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", cancelledApp.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reviewReq)))
                .andExpect(status().isBadRequest());

        // Reviewer cannot manually set CANCELLED
        UpdateApplicationStatusRequest manualCancel = new UpdateApplicationStatusRequest();
        manualCancel.setStatus(ApplicationStatus.CANCELLED);
        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", appliedApp.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(manualCancel)))
                .andExpect(status().isBadRequest());

        // Student cannot withdraw CANCELLED application
        mockMvc.perform(patch("/api/v1/applications/{id}/withdraw", cancelledApp.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isBadRequest());

        // Cannot schedule interview
        ScheduleInterviewRequest intReq = new ScheduleInterviewRequest();
        intReq.setApplicationId(cancelledApp.getId());
        intReq.setRoundName("Blocked Round");
        intReq.setRoundNumber(1);
        intReq.setInterviewType(InterviewType.TECHNICAL);
        intReq.setInterviewMode(InterviewMode.ONLINE);
        intReq.setScheduledAt(LocalDateTime.now().plusDays(2));
        intReq.setDurationMinutes(45);
        intReq.setMeetingLink("https://meet.example.com/blocked");
        intReq.setInterviewerName("Panel");
        intReq.setInterviewerEmail("panel@acme-pt016.com");
        mockMvc.perform(post("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(intReq)))
                .andExpect(status().isBadRequest());

        // Cannot create offer
        CreateOfferRequest offerReq = new CreateOfferRequest();
        offerReq.setApplicationId(cancelledApp.getId());
        offerReq.setJobTitle("Blocked Offer");
        offerReq.setEmploymentType(EmploymentType.FULL_TIME);
        offerReq.setWorkLocation("Jaipur");
        offerReq.setCtcLpa(new BigDecimal("18.00"));
        offerReq.setOfferExpiryDate(LocalDateTime.now().plusDays(10));
        offerReq.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        mockMvc.perform(post("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(offerReq)))
                .andExpect(status().isBadRequest());

        // Cannot mark attendance
        MarkAttendanceRequest attReq = new MarkAttendanceRequest();
        attReq.setApplicationId(cancelledApp.getId());
        attReq.setStatus(AttendanceStatus.PRESENT);
        mockMvc.perform(post("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(attReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelDriveViaPutUpdate_invokesSameCascadeIncludingApplications() throws Exception {
        PlacementDrive drive = saveDrive(DriveStatus.OPEN);
        Application app = saveApp(studentA, drive, ApplicationStatus.SELECTED);
        Interview scheduled = saveInterview(app, "Tech R1", 1, InterviewStatus.SCHEDULED);
        Offer pending = saveOffer(app, OfferStatus.PENDING, LocalDateTime.now().plusDays(4));
        notificationRepository.deleteAllInBatch();

        PlacementDriveRequest updateReq = new PlacementDriveRequest();
        updateReq.setCompanyId(company.getId());
        updateReq.setJobTitle("Updated SWE");
        updateReq.setJobDescription("Updated description");
        updateReq.setJobLocation("Jaipur");
        updateReq.setWorkMode(WorkMode.HYBRID);
        updateReq.setEmploymentType(EmploymentType.FULL_TIME);
        updateReq.setCtcLpa(new BigDecimal("18.00"));
        updateReq.setMinCgpa(new BigDecimal("7.00"));
        updateReq.setMaxActiveBacklogs(0);
        updateReq.setEligibleBranches(List.of("CSE"));
        updateReq.setEligibleGraduationYears(List.of(2027));
        updateReq.setVacancies(5);
        updateReq.setApplicationOpeningDate(LocalDateTime.now().minusDays(1));
        updateReq.setApplicationClosingDate(LocalDateTime.now().plusDays(5));
        updateReq.setStatus(DriveStatus.CANCELLED);

        mockMvc.perform(put("/api/v1/drives/{id}", drive.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        assertThat(applicationRepository.findById(app.getId()).orElseThrow().getStatus()).isEqualTo(ApplicationStatus.CANCELLED);
        assertThat(interviewRepository.findById(scheduled.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.CANCELLED);
        assertThat(offerRepository.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.WITHDRAWN);
    }

    @Test
    void cancellationRollback_preventsPartialMutationAndNotifications() {
        PlacementDrive drive = saveDrive(DriveStatus.OPEN);
        Application app = saveApp(studentA, drive, ApplicationStatus.SELECTED);
        Interview scheduled = saveInterview(app, "Rollback R1", 1, InterviewStatus.SCHEDULED);
        Offer pending = saveOffer(app, OfferStatus.PENDING, LocalDateTime.now().plusDays(4));
        notificationRepository.deleteAllInBatch();

        DriveStatusUpdateRequest cancelReq = new DriveStatusUpdateRequest();
        cancelReq.setStatus(DriveStatus.CANCELLED);

        transactionTemplate.executeWithoutResult(status -> {
            driveService.updateDriveStatus(drive.getId(), cancelReq);
            status.setRollbackOnly();
        });

        assertThat(driveRepository.findById(drive.getId()).orElseThrow().getStatus()).isEqualTo(DriveStatus.OPEN);
        assertThat(applicationRepository.findById(app.getId()).orElseThrow().getStatus()).isEqualTo(ApplicationStatus.SELECTED);
        assertThat(interviewRepository.findById(scheduled.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.SCHEDULED);
        assertThat(offerRepository.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.PENDING);
        assertThat(notificationRepository.count()).isZero();
    }

    @Test
    void concurrentCancellation_producesConsistentStateWithoutDeadlockOrDuplicateNotifications() throws Exception {
        PlacementDrive drive = saveDrive(DriveStatus.OPEN);
        Application app = saveApp(studentA, drive, ApplicationStatus.SELECTED);
        Interview scheduled = saveInterview(app, "Concurrent R1", 1, InterviewStatus.SCHEDULED);
        Offer pending = saveOffer(app, OfferStatus.PENDING, LocalDateTime.now().plusDays(4));
        notificationRepository.deleteAllInBatch();

        DriveStatusUpdateRequest cancelReq = new DriveStatusUpdateRequest();
        cancelReq.setStatus(DriveStatus.CANCELLED);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<DriveStatus> f1 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return driveService.updateDriveStatus(drive.getId(), cancelReq).getStatus();
        });
        Future<DriveStatus> f2 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return driveService.updateDriveStatus(drive.getId(), cancelReq).getStatus();
        });

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        assertThat(f1.get(10, TimeUnit.SECONDS)).isEqualTo(DriveStatus.CANCELLED);
        assertThat(f2.get(10, TimeUnit.SECONDS)).isEqualTo(DriveStatus.CANCELLED);
        pool.shutdown();

        assertThat(driveRepository.findById(drive.getId()).orElseThrow().getStatus()).isEqualTo(DriveStatus.CANCELLED);
        assertThat(applicationRepository.findById(app.getId()).orElseThrow().getStatus()).isEqualTo(ApplicationStatus.CANCELLED);
        assertThat(interviewRepository.findById(scheduled.getId()).orElseThrow().getStatus()).isEqualTo(InterviewStatus.CANCELLED);
        assertThat(offerRepository.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo(OfferStatus.WITHDRAWN);
        // 3 recipients for DRIVE cancelled (company, branch admin, super admin) + 4 recipients each for
        // APP cancelled, INT cancelled & OFFER withdrawn (student, company, branch admin, super admin) = 15 total
        assertThat(notificationRepository.count()).isEqualTo(15);
    }

    private User saveUser(String name, String email, UserRole role, DepartmentBranch branch) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("StrongPass@123"));
        u.setRole(role);
        u.setInstitution(branch != null ? Institution.JECRC_FOUNDATION : null);
        u.setBranch(branch);
        u.setEnabled(true);
        u.setEmailVerified(true);
        return userRepository.saveAndFlush(u);
    }

    private Student saveStudent(String name, String email, String enrollment, DepartmentBranch branch) {
        User u = saveUser(name, email, UserRole.STUDENT, branch);
        Student s = new Student();
        s.setUser(u);
        s.setCollegeName("JECRC Foundation");
        s.setCourse("B.Tech");
        s.setBranch(branch.getCode());
        s.setEnrollmentNumber(enrollment);
        s.setCurrentSemester(7);
        s.setGraduationYear(2027);
        s.setCgpa(new BigDecimal("8.50"));
        s.setActiveBacklogs(0);
        s.setTotalBacklogs(0);
        s.setVerificationStatus(VerificationStatus.VERIFIED);
        s.setPlacementStatus(PlacementStatus.UNPLACED);
        return studentRepository.saveAndFlush(s);
    }

    private Company saveCompany(User owner, String name) {
        Company c = new Company();
        c.setUser(owner);
        c.setCompanyName(name);
        c.setIndustry("Software");
        c.setLocation("Jaipur");
        c.setCompanySize(CompanySize.MEDIUM_201_1000);
        c.setContactEmail(owner.getEmail());
        c.setRecruiterInfo(new RecruiterInfo("HR", "Lead", owner.getEmail(), null, null));
        c.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        return companyRepository.saveAndFlush(c);
    }

    private PlacementDrive saveDrive(DriveStatus status) {
        PlacementDrive d = new PlacementDrive();
        d.setCompany(company);
        d.setJobTitle("Backend Engineer");
        d.setJobDescription("Engineering role");
        d.setJobLocation("Jaipur");
        d.setWorkMode(WorkMode.HYBRID);
        d.setEmploymentType(EmploymentType.FULL_TIME);
        d.setCtcLpa(new BigDecimal("18.00"));
        d.setMinCgpa(new BigDecimal("7.00"));
        d.setMaxActiveBacklogs(0);
        d.setEligibleBranches(Set.of("CSE", "IT"));
        d.setEligibleGraduationYears(Set.of(2027));
        d.setVacancies(5);
        d.setApplicationOpeningDate(LocalDateTime.now().minusDays(2));
        d.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        d.setStatus(status);
        return driveRepository.saveAndFlush(d);
    }

    private Application saveApp(Student student, PlacementDrive drive, ApplicationStatus status) {
        Application a = new Application();
        a.setStudent(student);
        a.setDrive(drive);
        a.setStatus(status);
        return applicationRepository.saveAndFlush(a);
    }

    private Interview saveInterview(Application app, String roundName, int roundNo, InterviewStatus status) {
        Interview i = new Interview();
        i.setApplication(app);
        i.setRoundName(roundName);
        i.setRoundNumber(roundNo);
        i.setInterviewType(InterviewType.TECHNICAL);
        i.setInterviewMode(InterviewMode.ONLINE);
        i.setScheduledAt(LocalDateTime.now().plusDays(2 + roundNo));
        i.setDurationMinutes(60);
        i.setMeetingLink("https://meet.example.com/" + roundNo);
        i.setInterviewerName("Panel");
        i.setInterviewerEmail("panel@acme-pt016.com");
        i.setStatus(status);
        return interviewRepository.saveAndFlush(i);
    }

    private Offer saveOffer(Application app, OfferStatus status, LocalDateTime expiry) {
        Offer o = new Offer();
        o.setApplication(app);
        o.setJobTitle(app.getDrive().getJobTitle());
        o.setEmploymentType(EmploymentType.FULL_TIME);
        o.setWorkLocation("Jaipur");
        o.setCtcLpa(new BigDecimal("18.00"));
        o.setOfferReleaseDate(LocalDateTime.now().minusDays(1));
        o.setOfferExpiryDate(expiry);
        o.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        o.setStatus(status);
        return offerRepository.saveAndFlush(o);
    }
}
