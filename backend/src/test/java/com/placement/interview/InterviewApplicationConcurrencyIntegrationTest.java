package com.placement.interview;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.application.service.ApplicationService;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.dto.InterviewFeedbackRequest;
import com.placement.interview.dto.InterviewResponse;
import com.placement.interview.dto.ScheduleInterviewRequest;
import com.placement.interview.dto.UpdateInterviewRequest;
import com.placement.interview.dto.UpdateInterviewStatusRequest;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewRecommendation;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.interview.service.InterviewService;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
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
import com.placement.support.CapturingTestMailSender;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class InterviewApplicationConcurrencyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private InterviewService interviewService;
    @Autowired
    private ApplicationService applicationService;
    @Autowired
    private CapturingTestMailSender mailSender;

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
    private ResumeRepository resumeRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private EmailVerificationOtpRepository otpRepository;
    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    @AfterEach
    void cleanDb() {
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
        otpRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        mailSender.clear();
    }

    @Test
    void concurrentRescheduleVsSchedule_serializesOnStudentLockAndPreventsOverlaps() throws Exception {
        TestFixture fixture = setupTwoCompaniesAndStudent("resched");

        LocalDateTime initialSlot = LocalDateTime.now().plusDays(4).withHour(14).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime targetConflictSlot = LocalDateTime.now().plusDays(4).withHour(10).withMinute(0).withSecond(0).withNano(0);

        InterviewResponse acmeInterview = interviewService.scheduleInterviewByCompany(
                fixture.acmeUserId(),
                buildScheduleReq(fixture.appAcmeId(), 1, initialSlot, 60)
        );
        notificationRepository.deleteAllInBatch();

        CountDownLatch lockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<Void> rescheduleFuture = pool.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                UpdateInterviewRequest rescheduleReq = new UpdateInterviewRequest();
                rescheduleReq.setRoundName("Round 1 Updated");
                rescheduleReq.setRoundNumber(1);
                rescheduleReq.setInterviewType(InterviewType.TECHNICAL);
                rescheduleReq.setInterviewMode(InterviewMode.ONLINE);
                rescheduleReq.setScheduledAt(targetConflictSlot);
                rescheduleReq.setDurationMinutes(60);
                rescheduleReq.setMeetingLink("https://meet.acme.com/rescheduled");
                rescheduleReq.setInterviewerName("Panelist");
                rescheduleReq.setInterviewerEmail("panel@acme.com");

                interviewService.updateInterviewByCompany(fixture.acmeUserId(), acmeInterview.getId(), rescheduleReq);
                lockHeld.countDown();
                sleepQuietly(150);
            });
            return null;
        });

        assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();

        Future<Boolean> competingScheduleBlocked = pool.submit(() -> {
            try {
                interviewService.scheduleInterviewByCompany(
                        fixture.betaUserId(),
                        buildScheduleReq(fixture.appBetaId(), 1, targetConflictSlot.plusMinutes(30), 45)
                );
                return false;
            } catch (DuplicateResourceException ex) {
                return ex.getMessage().contains("conflicting interview");
            }
        });

        rescheduleFuture.get(10, TimeUnit.SECONDS);
        boolean blocked = competingScheduleBlocked.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(blocked).isTrue();
        assertThat(interviewRepository.count()).isEqualTo(1);
        assertThat(interviewRepository.findById(acmeInterview.getId()).orElseThrow().getScheduledAt())
                .isEqualTo(targetConflictSlot);
        assertThat(notificationRepository.findAll())
                .extracting(n -> n.getNotificationType())
                .containsOnly(NotificationType.INTERVIEW_RESCHEDULED);
    }

    @Test
    void concurrentUpdateAndFeedbackVsCancelStatus_rejectsStaleMutationsAfterCancellation() throws Exception {
        TestFixture fixture = setupTwoCompaniesAndStudent("cancel");
        LocalDateTime slot = LocalDateTime.now().plusDays(3).withHour(11).withMinute(0).withSecond(0).withNano(0);

        InterviewResponse interview = interviewService.scheduleInterviewByCompany(
                fixture.acmeUserId(),
                buildScheduleReq(fixture.appAcmeId(), 1, slot, 60)
        );
        notificationRepository.deleteAllInBatch();

        CountDownLatch lockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);

        Future<Void> cancelFuture = pool.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                UpdateInterviewStatusRequest cancelReq = new UpdateInterviewStatusRequest();
                cancelReq.setStatus(InterviewStatus.CANCELLED);
                cancelReq.setInternalRemarks("Drive postponed");
                interviewService.updateInterviewStatusByAdmin(fixture.adminUserId(), interview.getId(), cancelReq);
                lockHeld.countDown();
                sleepQuietly(150);
            });
            return null;
        });

        assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();

        Future<Boolean> rescheduleBlocked = pool.submit(() -> {
            UpdateInterviewRequest updateReq = new UpdateInterviewRequest();
            updateReq.setRoundName("Round 1");
            updateReq.setRoundNumber(1);
            updateReq.setInterviewType(InterviewType.TECHNICAL);
            updateReq.setInterviewMode(InterviewMode.ONLINE);
            updateReq.setScheduledAt(slot.plusDays(1));
            updateReq.setDurationMinutes(60);
            updateReq.setMeetingLink("https://meet.acme.com/new");
            updateReq.setInterviewerName("Panel");
            updateReq.setInterviewerEmail("panel@acme.com");
            try {
                interviewService.updateInterviewByCompany(fixture.acmeUserId(), interview.getId(), updateReq);
                return false;
            } catch (BadRequestException ex) {
                return ex.getMessage().contains("CANCELLED");
            }
        });

        Future<Boolean> feedbackBlocked = pool.submit(() -> {
            InterviewFeedbackRequest feedbackReq = new InterviewFeedbackRequest();
            feedbackReq.setTechnicalRating(8);
            feedbackReq.setCommunicationRating(8);
            feedbackReq.setProblemSolvingRating(8);
            feedbackReq.setOverallScore(new BigDecimal("82.00"));
            feedbackReq.setStrengths("Solid");
            feedbackReq.setRecommendation(InterviewRecommendation.HIRE);
            try {
                interviewService.submitFeedbackByCompany(fixture.acmeUserId(), interview.getId(), feedbackReq);
                return false;
            } catch (BadRequestException ex) {
                return ex.getMessage().contains("CANCELLED");
            }
        });

        cancelFuture.get(10, TimeUnit.SECONDS);
        assertThat(rescheduleBlocked.get(10, TimeUnit.SECONDS)).isTrue();
        assertThat(feedbackBlocked.get(10, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        var persisted = interviewRepository.findById(interview.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(InterviewStatus.CANCELLED);
        assertThat(persisted.getFeedback()).isNull();
        assertThat(notificationRepository.findAll())
                .extracting(n -> n.getNotificationType())
                .containsOnly(NotificationType.INTERVIEW_CANCELLED);
    }

    @Test
    void concurrentWithdrawalVsReviewerStatusUpdate_serializesTransitionAndNotifications() throws Exception {
        TestFixture fixture = setupTwoCompaniesAndStudent("withdraw_review");

        CountDownLatch lockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<Void> withdrawFuture = pool.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                applicationService.withdrawMyApplication(fixture.studentUserId(), fixture.appAcmeId());
                lockHeld.countDown();
                sleepQuietly(150);
            });
            return null;
        });

        assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();

        Future<Boolean> reviewerBlocked = pool.submit(() -> {
            UpdateApplicationStatusRequest reviewReq = new UpdateApplicationStatusRequest();
            reviewReq.setStatus(ApplicationStatus.UNDER_REVIEW);
            reviewReq.setRemarks("Shortlisting candidate");
            try {
                applicationService.updateApplicationStatusByCompany(
                        fixture.acmeUserId(), fixture.appAcmeId(), reviewReq
                );
                return false;
            } catch (BadRequestException ex) {
                return ex.getMessage().contains("WITHDRAWN");
            }
        });

        withdrawFuture.get(10, TimeUnit.SECONDS);
        assertThat(reviewerBlocked.get(10, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        assertThat(applicationRepository.findById(fixture.appAcmeId()).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.WITHDRAWN);
        assertThat(notificationRepository.findAll())
                .extracting(n -> n.getNotificationType())
                .containsOnly(NotificationType.APPLICATION_WITHDRAWN);
    }

    @Test
    void concurrentWithdrawalVsInterviewScheduling_blocksSchedulingAfterWithdrawal() throws Exception {
        TestFixture fixture = setupTwoCompaniesAndStudent("withdraw_sched");

        CountDownLatch lockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<Void> withdrawFuture = pool.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                applicationService.withdrawMyApplication(fixture.studentUserId(), fixture.appAcmeId());
                lockHeld.countDown();
                sleepQuietly(150);
            });
            return null;
        });

        assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();

        Future<Boolean> schedulingBlocked = pool.submit(() -> {
            try {
                interviewService.scheduleInterviewByCompany(
                        fixture.acmeUserId(),
                        buildScheduleReq(fixture.appAcmeId(), 1, LocalDateTime.now().plusDays(2), 45)
                );
                return false;
            } catch (BadRequestException ex) {
                return ex.getMessage().contains("WITHDRAWN");
            }
        });

        withdrawFuture.get(10, TimeUnit.SECONDS);
        assertThat(schedulingBlocked.get(10, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        assertThat(interviewRepository.count()).isZero();
        assertThat(applicationRepository.findById(fixture.appAcmeId()).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.WITHDRAWN);
        assertThat(notificationRepository.findAll())
                .extracting(n -> n.getNotificationType())
                .containsOnly(NotificationType.APPLICATION_WITHDRAWN);
    }

    private ScheduleInterviewRequest buildScheduleReq(
            long applicationId,
            int roundNumber,
            LocalDateTime scheduledAt,
            int durationMinutes
    ) {
        ScheduleInterviewRequest req = new ScheduleInterviewRequest();
        req.setApplicationId(applicationId);
        req.setRoundName("Round " + roundNumber);
        req.setRoundNumber(roundNumber);
        req.setInterviewType(InterviewType.TECHNICAL);
        req.setInterviewMode(InterviewMode.ONLINE);
        req.setScheduledAt(scheduledAt);
        req.setDurationMinutes(durationMinutes);
        req.setMeetingLink("https://meet.acme.com/r" + roundNumber);
        req.setInterviewerName("Panelist");
        req.setInterviewerEmail("panel@acme.com");
        return req;
    }

    private TestFixture setupTwoCompaniesAndStudent(String suffix) throws Exception {
        String adminEmail = "tpo." + suffix + "@college.edu";
        User admin = new User();
        admin.setFullName("Admin");
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        admin.setEmailVerified(true);
        userRepository.saveAndFlush(admin);
        String adminToken = login(adminEmail, "AdminPass@123");

        String acmeEmail = "hr.acme." + suffix + "@acme.com";
        String acmeToken = registerAndToken("Acme HR", acmeEmail, UserRole.COMPANY);
        long acmeCompanyId = createAndVerifyCompany(adminToken, acmeToken, "Acme " + suffix, acmeEmail);
        long acmeUserId = userRepository.findByEmail(acmeEmail).orElseThrow().getId();

        String betaEmail = "hr.beta." + suffix + "@beta.com";
        String betaToken = registerAndToken("Beta HR", betaEmail, UserRole.COMPANY);
        long betaCompanyId = createAndVerifyCompany(adminToken, betaToken, "Beta " + suffix, betaEmail);
        long betaUserId = userRepository.findByEmail(betaEmail).orElseThrow().getId();

        String studentEmail = "stud." + suffix + ".it27@jecrc.ac.in";
        String studentToken = registerAndToken("Student " + suffix, studentEmail, UserRole.STUDENT);
        long studentUserId = userRepository.findByEmail(studentEmail).orElseThrow().getId();
        createAndVerifyStudent(adminToken, studentToken, "23BCON_" + suffix);

        long acmeDriveId = createOpenDrive(adminToken, acmeCompanyId, "Role A " + suffix);
        long betaDriveId = createOpenDrive(adminToken, betaCompanyId, "Role B " + suffix);

        long appAcmeId = applyToDrive(studentToken, acmeDriveId);
        long appBetaId = applyToDrive(studentToken, betaDriveId);
        notificationRepository.deleteAllInBatch();

        return new TestFixture(admin.getId(), acmeUserId, betaUserId, studentUserId, appAcmeId, appBetaId);
    }

    private String registerAndToken(String fullName, String email, UserRole role) throws Exception {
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
            verifyReq.setOtp(mailSender.getLatestOtpFor(email));
            mockMvc.perform(post("/api/v1/auth/verify-email")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(verifyReq)))
                    .andExpect(status().isOk());
            return login(email, "StrongPass@123");
        }
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private String login(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private long createAndVerifyCompany(String adminToken, String coToken, String name, String email) throws Exception {
        RecruiterInfoDto ri = new RecruiterInfoDto();
        ri.setName("Recruiter");
        ri.setEmail(email);
        CompanyProfileRequest req = new CompanyProfileRequest();
        req.setCompanyName(name);
        req.setIndustry("Software");
        req.setLocation("Jaipur");
        req.setCompanySize(CompanySize.MEDIUM_201_1000);
        req.setContactEmail(email);
        req.setRecruiterInfo(ri);

        long companyId = extractId(mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn());

        CompanyVerificationRequest verify = new CompanyVerificationRequest();
        verify.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify)))
                .andExpect(status().isOk());
        return companyId;
    }

    private void createAndVerifyStudent(String adminToken, String studentToken, String enrollment) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC Foundation");
        academic.setCourse("B.Tech");
        academic.setBranch("IT");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.80"));
        academic.setActiveBacklogs(0);

        StudentProfileRequest profile = new StudentProfileRequest();
        profile.setAcademicDetails(academic);

        long studentId = extractId(mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile)))
                .andExpect(status().isCreated())
                .andReturn());

        UpdateSkillsRequest skills = new UpdateSkillsRequest();
        skills.setSkills(List.of("Java"));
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
        req.setJobDescription("Engineering position.");
        req.setJobLocation("Jaipur");
        req.setWorkMode(WorkMode.ONSITE);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("15.00"));
        req.setMinCgpa(new BigDecimal("7.00"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(List.of("IT", "CSE"));
        req.setEligibleGraduationYears(List.of(2027));
        req.setRequiredSkills(List.of("Java"));
        req.setVacancies(5);
        req.setApplicationOpeningDate(now.minusHours(1));
        req.setApplicationClosingDate(now.plusDays(10));
        req.setStatus(DriveStatus.OPEN);

        return extractId(mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private long applyToDrive(String studentToken, long driveId) throws Exception {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(driveId);
        return extractId(mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private long extractId(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private record TestFixture(
            long adminUserId,
            long acmeUserId,
            long betaUserId,
            long studentUserId,
            long appAcmeId,
            long appBetaId
    ) {
    }
}
