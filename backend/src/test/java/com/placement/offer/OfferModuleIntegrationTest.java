package com.placement.offer;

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
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.repository.StudentRepository;
import com.placement.support.CapturingTestMailSender;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.dto.ScheduleInterviewRequest;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.interview.service.InterviewService;
import com.placement.offer.dto.CreateOfferRequest;
import com.placement.offer.dto.OfferResponse;
import com.placement.offer.dto.StudentOfferDecisionRequest;
import com.placement.offer.dto.UpdateOfferRequest;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.offer.service.OfferExpiryScheduler;
import com.placement.offer.service.OfferService;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.StudentVerificationRequest;
import com.placement.student.dto.UpdateSkillsRequest;
import com.placement.student.entity.VerificationStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OfferModuleIntegrationTest {

    @TempDir
    static Path tempLetterStorage;

    @DynamicPropertySource
    static void registerOfferStorage(DynamicPropertyRegistry registry) {
        registry.add("app.offer.letter-storage-dir", () -> tempLetterStorage.toAbsolutePath().toString());
        registry.add("app.offer.max-letter-file-size-bytes", () -> "5242880");
    }

    private static final byte[] OFFER_LETTER_V1 = (
            "%PDF-1.4\n1 0 obj\n<< /Title (Offer Letter V1) >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    private static final byte[] OFFER_LETTER_V2 = (
            "%PDF-1.5\n1 0 obj\n<< /Title (Offer Letter V2 Final) >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OfferRepository offerRepository;
    @Autowired
    private OfferService offerService;
    @Autowired
    private OfferExpiryScheduler offerExpiryScheduler;
    @Autowired
    private ApplicationService applicationService;
    @Autowired
    private InterviewService interviewService;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private CapturingTestMailSender capturingTestMailSender;
    @Autowired
    private AttendanceRepository attendanceRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private NotificationAnnouncementRepository announcementRepository;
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

    @BeforeEach
    @AfterEach
    void cleanDbAndStorage() throws Exception {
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
        capturingTestMailSender.clear();

        if (Files.exists(tempLetterStorage)) {
            try (var walk = Files.walk(tempLetterStorage)) {
                walk.filter(p -> !p.equals(tempLetterStorage))
                        .sorted((a, b) -> b.compareTo(a))
                        .forEach(p -> {
                            try {
                                Files.deleteIfExists(p);
                            } catch (Exception ignored) {
                            }
                        });
            }
        }
    }

    @Test
    void offerLifecycle_enforcesSelectionLettersIsolationPolicyAndPlacementStatusEndToEnd() throws Exception {
        // 1. Seed Admin & Companies & Students
        seedAdmin("tpo.phase8@college.edu");
        String adminToken = loginAndExtractToken("tpo.phase8@college.edu", "AdminPass@123");

        String acmeToken = registerAndExtractToken("Acme HR", "hr@acme.p8.com", UserRole.COMPANY);
        long acmeId = createAndVerifyCompany(adminToken, acmeToken, "Acme Phase8");

        String betaToken = registerAndExtractToken("Beta HR", "hr@beta.p8.com", UserRole.COMPANY);
        long betaId = createAndVerifyCompany(adminToken, betaToken, "Beta Phase8");

        String studentAToken = registerAndExtractToken("Diya Kapoor", "diya.p8.cse27@jecrc.ac.in", UserRole.STUDENT);
        long studentAId = createAndVerifyStudent(adminToken, studentAToken, "23BCON981");

        String studentBToken = registerAndExtractToken("Vikram Rao", "vikram.p8.it27@jecrc.ac.in", UserRole.STUDENT);
        long studentBId = createAndVerifyStudent(adminToken, studentBToken, "23BCON982");

        // 2. Open drives and submit applications
        long acmeDriveId = createOpenDrive(adminToken, acmeId, "Backend Developer");
        long betaDriveId = createOpenDrive(adminToken, betaId, "Platform Engineer");

        long appAAcmeId = applyToDrive(studentAToken, acmeDriveId);
        long appABetaId = applyToDrive(studentAToken, betaDriveId);
        long appBAcmeId = applyToDrive(studentBToken, acmeDriveId);

        // Cannot create offer for non-SELECTED application
        mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(appAAcmeId))))
                .andExpect(status().isBadRequest());

        // Move applications to SELECTED
        selectApplication(adminToken, appAAcmeId);
        selectApplication(adminToken, appABetaId);
        selectApplication(adminToken, appBAcmeId);

        // Cross-company rejection when Beta tries issuing offer on Acme's application
        mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(appAAcmeId))))
                .andExpect(status().isForbidden());

        // 3. Acme & Beta create offers for Student A (allowMultipleOffers=true) and Student B
        long offerAAcmeId = extractId(mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(appAAcmeId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn());

        // Duplicate offer for same application returns 409 Conflict
        mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(appAAcmeId))))
                .andExpect(status().isConflict());

        // Student A cannot see unreleased DRAFT offer
        mockMvc.perform(get("/api/v1/offers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(get("/api/v1/offers/me/{id}", offerAAcmeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isForbidden());

        // Acme updates draft offer and uploads + replaces offer letter PDF
        UpdateOfferRequest updateDraft = buildCreateOfferReq(appAAcmeId);
        updateDraft.setCtcLpa(new BigDecimal("21.00"));
        mockMvc.perform(put("/api/v1/offers/company/{id}", offerAAcmeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDraft)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ctcLpa").value(21.00));

        MockMultipartFile v1 = new MockMultipartFile("file", "offer_v1.pdf", MediaType.APPLICATION_PDF_VALUE, OFFER_LETTER_V1);
        mockMvc.perform(multipart("/api/v1/offers/company/{id}/letter", offerAAcmeId)
                        .file(v1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.offerLetterAvailable").value(true))
                .andExpect(jsonPath("$.data.offerLetterStorageKey").doesNotExist());

        MockMultipartFile v2 = new MockMultipartFile("file", "offer_v2.pdf", MediaType.APPLICATION_PDF_VALUE, OFFER_LETTER_V2);
        mockMvc.perform(multipart("/api/v1/offers/company/{id}/letter", offerAAcmeId)
                        .file(v2)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken))
                .andExpect(status().isOk());
        assertThat(countStoredOfferLetters()).isEqualTo(1);

        // Release Acme & Beta offers for Student A
        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", offerAAcmeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        long offerABetaId = extractId(mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(appABetaId))))
                .andExpect(status().isCreated())
                .andReturn());

        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", offerABetaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaToken))
                .andExpect(status().isOk());

        // Student A downloads Acme letter, rejects Beta cross-student access, accepts Acme -> student PLACED
        mockMvc.perform(get("/api/v1/offers/me/{id}/letter", offerAAcmeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(OFFER_LETTER_V2));

        mockMvc.perform(get("/api/v1/offers/me/{id}", offerAAcmeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentBToken))
                .andExpect(status().isForbidden());

        StudentOfferDecisionRequest acceptReq = new StudentOfferDecisionRequest();
        acceptReq.setResponseRemarks("Delighted to accept");
        mockMvc.perform(patch("/api/v1/offers/me/{id}/accept", offerAAcmeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.studentPlacementStatus").value("PLACED"));

        // Single-acceptance policy prevents accepting second offer from Beta
        mockMvc.perform(patch("/api/v1/offers/me/{id}/accept", offerABetaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isConflict());

        // Withdraw Beta's still-PENDING offer; Student A stays PLACED
        mockMvc.perform(patch("/api/v1/offers/{id}/withdraw", offerABetaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"));

        mockMvc.perform(get("/api/v1/students/{studentId}", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.placementStatus").value("PLACED"));

        // 4. Admin creates & deletes draft offer for Student B with PDF -> PDF cleaned from disk
        long draftBId = extractId(mockMvc.perform(post("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(appBAcmeId))))
                .andExpect(status().isCreated())
                .andReturn());

        mockMvc.perform(multipart("/api/v1/offers/{id}/letter", draftBId)
                        .file(v1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertThat(countStoredOfferLetters()).isEqualTo(2);

        mockMvc.perform(delete("/api/v1/offers/{id}", draftBId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertThat(countStoredOfferLetters()).isEqualTo(1);
    }

    @Test
    void placedStudentRestrictionsExpiryReadsAndScheduler_areEnforcedEndToEnd() throws Exception {
        seedAdmin("tpo.harden@college.edu");
        String adminToken = loginAndExtractToken("tpo.harden@college.edu", "AdminPass@123");

        String co1Token = registerAndExtractToken("Hard Co1", "hr@hard1.com", UserRole.COMPANY);
        long co1Id = createAndVerifyCompany(adminToken, co1Token, "HardCorp One");

        String co2Token = registerAndExtractToken("Hard Co2", "hr@hard2.com", UserRole.COMPANY);
        long co2Id = createAndVerifyCompany(adminToken, co2Token, "HardCorp Two");

        String studentToken = registerAndExtractToken("Neha Joshi", "neha.harden.ce27@jecrc.ac.in", UserRole.STUDENT);
        createAndVerifyStudent(adminToken, studentToken, "23BCON991");

        long drive1 = createOpenDrive(adminToken, co1Id, "SDE 1");
        long drive2 = createOpenDrive(adminToken, co2Id, "SDE 2");
        long drive3 = createOpenDrive(adminToken, co1Id, "SDE 3");
        long drive4New = createOpenDrive(adminToken, co2Id, "SDE 4 New");

        long app1 = applyToDrive(studentToken, drive1);
        long app2 = applyToDrive(studentToken, drive2);
        long app3 = applyToDrive(studentToken, drive3);

        // Schedule interview while UNPLACED so historical interview exists
        ScheduleInterviewRequest interviewReq = new ScheduleInterviewRequest();
        interviewReq.setApplicationId(app1);
        interviewReq.setRoundName("Tech Screening");
        interviewReq.setRoundNumber(1);
        interviewReq.setInterviewType(InterviewType.TECHNICAL);
        interviewReq.setInterviewMode(InterviewMode.ONLINE);
        interviewReq.setScheduledAt(LocalDateTime.now().plusDays(3));
        interviewReq.setDurationMinutes(45);
        interviewReq.setMeetingLink("https://meet.hard1.com/r1");
        interviewReq.setInterviewerName("Panel A");
        interviewReq.setInterviewerEmail("panel@hard1.com");

        long historicalInterviewId = extractId(mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + co1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(interviewReq)))
                .andExpect(status().isCreated())
                .andReturn());

        selectApplication(adminToken, app1);
        selectApplication(adminToken, app2);

        // Create and release Offer 1 (overdue expiry simulated on DB row) & Offer 2 (active)
        long expiredOfferId = extractId(mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + co1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(app1))))
                .andExpect(status().isCreated())
                .andReturn());
        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", expiredOfferId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + co1Token))
                .andExpect(status().isOk());

        long activeOfferId = extractId(mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + co2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(app2))))
                .andExpect(status().isCreated())
                .andReturn());
        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", activeOfferId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + co2Token))
                .andExpect(status().isOk());

        // Move expiredOffer's deadline into the past without invoking scheduler yet
        Offer overdueOffer = offerRepository.findById(expiredOfferId).orElseThrow();
        overdueOffer.setOfferExpiryDate(LocalDateTime.now().minusMinutes(5));
        offerRepository.saveAndFlush(overdueOffer);

        // Reading immediately shows EXPIRED (not PENDING), and accept/reject fail cleanly
        mockMvc.perform(get("/api/v1/offers/me/{id}", expiredOfferId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("EXPIRED"));

        mockMvc.perform(get("/api/v1/offers/company")
                        .param("status", "EXPIRED")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + co1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(patch("/api/v1/offers/me/{id}/accept", expiredOfferId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/v1/offers/me/{id}/reject", expiredOfferId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isBadRequest());

        // Now accept activeOffer -> Student becomes PLACED
        mockMvc.perform(patch("/api/v1/offers/me/{id}/accept", activeOfferId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.studentPlacementStatus").value("PLACED"));

        // Scheduled expiry task updates overdue PENDING offer in DB while leaving ACCEPTED untouched
        offerExpiryScheduler.expireOverdueOffers();
        assertThat(offerRepository.findById(expiredOfferId).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.EXPIRED);
        assertThat(offerRepository.findById(activeOfferId).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.ACCEPTED);

        // PLACED student restrictions:
        // 1. Ineligible for new drives
        mockMvc.perform(get("/api/v1/drives/{driveId}/eligibility", drive4New)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(false))
                .andExpect(jsonPath("$.data.placementStatusPassed").value(false));

        // 2. Cannot apply to new drive
        ApplyDriveRequest newApply = new ApplyDriveRequest();
        newApply.setDriveId(drive4New);
        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newApply)))
                .andExpect(status().isBadRequest());

        // 3. Cannot receive new interviews
        ScheduleInterviewRequest postPlacementInterview = new ScheduleInterviewRequest();
        postPlacementInterview.setApplicationId(app3);
        postPlacementInterview.setRoundName("Coding Round");
        postPlacementInterview.setRoundNumber(1);
        postPlacementInterview.setInterviewType(InterviewType.CODING);
        postPlacementInterview.setInterviewMode(InterviewMode.ONLINE);
        postPlacementInterview.setScheduledAt(LocalDateTime.now().plusDays(4));
        postPlacementInterview.setDurationMinutes(60);
        postPlacementInterview.setMeetingLink("https://meet.hard1.com/coding");
        postPlacementInterview.setInterviewerName("Panel B");
        postPlacementInterview.setInterviewerEmail("panelb@hard1.com");

        mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + co1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(postPlacementInterview)))
                .andExpect(status().isBadRequest());

        // 4. Cannot receive new offers even if selected
        selectApplication(adminToken, app3);
        mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + co1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(app3))))
                .andExpect(status().isBadRequest());

        // 5. Historical applications, interviews, and offers remain accessible
        mockMvc.perform(get("/api/v1/applications/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));

        mockMvc.perform(get("/api/v1/applications/{id}", app1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/interviews/me/{id}", historicalInterviewId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/offers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentOfferAcceptanceAndApplicationOrInterviewCreation_blockBehindLockAndSeePlaced() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        String adminEmail = "tpo.race." + suffix + "@college.edu";
        seedAdmin(adminEmail);
        String adminToken = loginAndExtractToken(adminEmail, "AdminPass@123");

        String coToken = registerAndExtractToken("Race Co", "hr.race." + suffix + "@comp.com", UserRole.COMPANY);
        long coId = createAndVerifyCompany(adminToken, coToken, "RaceCorp " + suffix);

        String studentEmail = "student.race." + suffix + ".me27@jecrc.ac.in";
        String studentToken = registerAndExtractToken("Race Student", studentEmail, UserRole.STUDENT);
        createAndVerifyStudent(adminToken, studentToken, "RACE" + suffix);

        long drive1 = createOpenDrive(adminToken, coId, "Offer Role");
        long drive2 = createOpenDrive(adminToken, coId, "Apply Role");
        long drive3 = createOpenDrive(adminToken, coId, "Interview Role");

        long appForOffer = applyToDrive(studentToken, drive1);
        long appForInterview = applyToDrive(studentToken, drive3);
        selectApplication(adminToken, appForOffer);

        long adminUserId = userRepository.findByEmail(adminEmail).orElseThrow().getId();
        OfferResponse created = offerService.createOfferByAdmin(adminUserId, buildCreateOfferReq(appForOffer));
        offerService.releaseOfferByAdmin(adminUserId, created.getId());

        long userId = userRepository.findByEmail(studentEmail).orElseThrow().getId();

        CountDownLatch lockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);

        Future<Void> acceptFuture = pool.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                offerService.acceptOffer(userId, created.getId(), null);
                lockHeld.countDown();
                try {
                    Thread.sleep(150);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            });
            return null;
        });

        lockHeld.await(5, TimeUnit.SECONDS);

        Future<Boolean> applyBlocked = pool.submit(() -> {
            ApplyDriveRequest applyReq = new ApplyDriveRequest();
            applyReq.setDriveId(drive2);
            try {
                applicationService.applyToDrive(userId, applyReq);
                return false;
            } catch (BadRequestException ex) {
                return ex.getMessage().contains("UNPLACED");
            }
        });

        Future<Boolean> interviewBlocked = pool.submit(() -> {
            ScheduleInterviewRequest intReq = new ScheduleInterviewRequest();
            intReq.setApplicationId(appForInterview);
            intReq.setRoundName("Tech Round");
            intReq.setRoundNumber(1);
            intReq.setInterviewType(InterviewType.TECHNICAL);
            intReq.setInterviewMode(InterviewMode.ONLINE);
            intReq.setScheduledAt(LocalDateTime.now().plusDays(3));
            intReq.setDurationMinutes(45);
            intReq.setMeetingLink("https://meet.race.com/r1");
            intReq.setInterviewerName("Panel");
            intReq.setInterviewerEmail("panel@race.com");
            try {
                interviewService.scheduleInterviewByAdmin(adminUserId, intReq);
                return false;
            } catch (BadRequestException ex) {
                return ex.getMessage().contains("UNPLACED");
            }
        });

        acceptFuture.get(10, TimeUnit.SECONDS);
        boolean applyWasRejectedAfterLock = applyBlocked.get(10, TimeUnit.SECONDS);
        boolean interviewWasRejectedAfterLock = interviewBlocked.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(applyWasRejectedAfterLock).isTrue();
        assertThat(interviewWasRejectedAfterLock).isTrue();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentStudentOfferAcceptance_serializesAndAllowsOnlyOneAcceptance() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        String adminEmail = "tpo.conc." + suffix + "@college.edu";
        seedAdmin(adminEmail);
        String adminToken = loginAndExtractToken(adminEmail, "AdminPass@123");

        String co1Token = registerAndExtractToken("Conc Co1", "co1." + suffix + "@comp.com", UserRole.COMPANY);
        long co1Id = createAndVerifyCompany(adminToken, co1Token, "ConcOne " + suffix);

        String co2Token = registerAndExtractToken("Conc Co2", "co2." + suffix + "@comp.com", UserRole.COMPANY);
        long co2Id = createAndVerifyCompany(adminToken, co2Token, "ConcTwo " + suffix);

        String studentEmail = "student.conc." + suffix + ".ee27@jecrc.ac.in";
        String studentToken = registerAndExtractToken("Conc Student", studentEmail, UserRole.STUDENT);
        createAndVerifyStudent(adminToken, studentToken, "CONC" + suffix);

        long drive1 = createOpenDrive(adminToken, co1Id, "Role One");
        long drive2 = createOpenDrive(adminToken, co2Id, "Role Two");

        long app1 = applyToDrive(studentToken, drive1);
        long app2 = applyToDrive(studentToken, drive2);
        selectApplication(adminToken, app1);
        selectApplication(adminToken, app2);

        long adminUserId = userRepository.findByEmail(adminEmail).orElseThrow().getId();
        OfferResponse o1 = offerService.createOfferByAdmin(adminUserId, buildCreateOfferReq(app1));
        OfferResponse o2 = offerService.createOfferByAdmin(adminUserId, buildCreateOfferReq(app2));
        offerService.releaseOfferByAdmin(adminUserId, o1.getId());
        offerService.releaseOfferByAdmin(adminUserId, o2.getId());

        long userId = userRepository.findByEmail(studentEmail).orElseThrow().getId();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Boolean> task1 = () -> tryAcceptConcurrently(userId, o1.getId(), ready, start);
        Callable<Boolean> task2 = () -> tryAcceptConcurrently(userId, o2.getId(), ready, start);

        Future<Boolean> f1 = pool.submit(task1);
        Future<Boolean> f2 = pool.submit(task2);
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();

        boolean r1 = f1.get(10, TimeUnit.SECONDS);
        boolean r2 = f2.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(r1 ^ r2).isTrue();
        long acceptedCount = offerRepository.findAll().stream()
                .filter(o -> o.getId().equals(o1.getId()) || o.getId().equals(o2.getId()))
                .filter(o -> o.getStatus() == com.placement.offer.entity.OfferStatus.ACCEPTED)
                .count();
        assertThat(acceptedCount).isEqualTo(1);
    }

    @Test
    void companyDraftOfferDeletion_enforcesOwnershipRolesNonDraftRejectionAndPdfCleanup() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        seedAdmin("tpo.del." + suffix + "@college.edu");
        String adminToken = loginAndExtractToken("tpo.del." + suffix + "@college.edu", "AdminPass@123");

        User branchAdmin = new User();
        branchAdmin.setFullName("Branch Admin");
        branchAdmin.setEmail("branch.del." + suffix + ".cse@jecrc.ac.in");
        branchAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        branchAdmin.setRole(UserRole.BRANCH_ADMIN);
        branchAdmin.setInstitution(com.placement.auth.entity.Institution.JECRC_FOUNDATION);
        branchAdmin.setBranch(com.placement.auth.entity.DepartmentBranch.CSE);
        branchAdmin.setEnabled(true);
        branchAdmin.setEmailVerified(true);
        userRepository.saveAndFlush(branchAdmin);
        String branchToken = loginAndExtractToken(branchAdmin.getEmail(), "AdminPass@123");

        String coAToken = registerAndExtractToken("CoA HR", "hr.a." + suffix + "@delco.com", UserRole.COMPANY);
        long coAId = createAndVerifyCompany(adminToken, coAToken, "DelCo A " + suffix);
        String coBToken = registerAndExtractToken("CoB HR", "hr.b." + suffix + "@delco.com", UserRole.COMPANY);
        createAndVerifyCompany(adminToken, coBToken, "DelCo B " + suffix);

        String s1Token = registerAndExtractToken("Student One", "s1.del." + suffix + ".cse27@jecrc.ac.in", UserRole.STUDENT);
        createAndVerifyStudent(adminToken, s1Token, "23DELA" + suffix.substring(Math.max(0, suffix.length() - 6)));
        String s2Token = registerAndExtractToken("Student Two", "s2.del." + suffix + ".cse27@jecrc.ac.in", UserRole.STUDENT);
        createAndVerifyStudent(adminToken, s2Token, "23DELB" + suffix.substring(Math.max(0, suffix.length() - 6)));

        long driveId = createOpenDrive(adminToken, coAId, "Platform Engineer");
        long app1 = applyToDrive(s1Token, driveId);
        long app2 = applyToDrive(s2Token, driveId);
        selectApplication(adminToken, app1);
        selectApplication(adminToken, app2);

        long draft1 = extractId(mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(app1))))
                .andExpect(status().isCreated())
                .andReturn());

        MockMultipartFile letter = new MockMultipartFile(
                "file", "co_draft.pdf", MediaType.APPLICATION_PDF_VALUE, OFFER_LETTER_V1
        );
        mockMvc.perform(multipart("/api/v1/offers/company/{id}/letter", draft1)
                        .file(letter)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAToken))
                .andExpect(status().isOk());
        assertThat(countStoredOfferLetters()).isEqualTo(1);

        // Role restrictions & cross-company ownership return 403 and preserve offer + PDF
        for (String forbiddenToken : List.of(coBToken, s1Token, adminToken, branchToken)) {
            mockMvc.perform(delete("/api/v1/offers/company/{id}", draft1)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + forbiddenToken))
                    .andExpect(status().isForbidden());
        }
        assertThat(offerRepository.existsById(draft1)).isTrue();
        assertThat(countStoredOfferLetters()).isEqualTo(1);

        // Non-DRAFT rejection (PENDING -> ACCEPTED) preserves offer and placement history
        mockMvc.perform(patch("/api/v1/offers/company/{id}/release", draft1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAToken))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/offers/company/{id}", draft1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAToken))
                .andExpect(status().isBadRequest());
        assertThat(offerRepository.existsById(draft1)).isTrue();

        mockMvc.perform(patch("/api/v1/offers/me/{id}/accept", draft1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + s1Token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/offers/company/{id}", draft1)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAToken))
                .andExpect(status().isBadRequest());
        assertThat(offerRepository.findById(draft1).orElseThrow().getStatus()).isEqualTo(OfferStatus.ACCEPTED);

        // Owned DRAFT offer with PDF succeeds and cleans PDF on disk after commit
        long draft2 = extractId(mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateOfferReq(app2))))
                .andExpect(status().isCreated())
                .andReturn());
        mockMvc.perform(multipart("/api/v1/offers/company/{id}/letter", draft2)
                        .file(letter)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAToken))
                .andExpect(status().isOk());
        assertThat(countStoredOfferLetters()).isEqualTo(2);

        mockMvc.perform(delete("/api/v1/offers/company/{id}", draft2)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertThat(offerRepository.existsById(draft2)).isFalse();
        assertThat(offerRepository.existsById(draft1)).isTrue();
        assertThat(countStoredOfferLetters()).isEqualTo(1);
    }

    private boolean tryAcceptConcurrently(
            long userId,
            long offerId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        try {
            offerService.acceptOffer(userId, offerId, null);
            return true;
        } catch (DuplicateResourceException ex) {
            return false;
        }
    }

    private long countStoredOfferLetters() throws Exception {
        try (var stream = Files.walk(tempLetterStorage)) {
            return stream.filter(Files::isRegularFile).count();
        }
    }

    private void seedAdmin(String email) {
        User admin = new User();
        admin.setFullName("Placement Officer");
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
    }

    private void selectApplication(String adminToken, long appId) throws Exception {
        UpdateApplicationStatusRequest underReview = new UpdateApplicationStatusRequest();
        underReview.setStatus(ApplicationStatus.UNDER_REVIEW);
        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", appId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(underReview)))
                .andExpect(status().isOk());

        UpdateApplicationStatusRequest shortlist = new UpdateApplicationStatusRequest();
        shortlist.setStatus(ApplicationStatus.SHORTLISTED);
        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", appId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shortlist)))
                .andExpect(status().isOk());

        UpdateApplicationStatusRequest select = new UpdateApplicationStatusRequest();
        select.setStatus(ApplicationStatus.SELECTED);
        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", appId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(select)))
                .andExpect(status().isOk());
    }

    private CreateOfferRequest buildCreateOfferReq(long appId) {
        CreateOfferRequest req = new CreateOfferRequest();
        req.setApplicationId(appId);
        req.setJobTitle("Backend Developer");
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setWorkLocation("Bengaluru");
        req.setCtcLpa(new BigDecimal("18.50"));
        req.setBaseSalary(new BigDecimal("1500000.00"));
        req.setJoiningBonus(new BigDecimal("200000.00"));
        req.setPerformanceBonus(new BigDecimal("150000.00"));
        req.setOtherCompensationDetails("Health insurance + relocation");
        req.setOfferExpiryDate(LocalDateTime.now().plusDays(10));
        req.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        req.setRecruiterRemarks("Excellent technical rounds");
        return req;
    }

    private long createAndVerifyCompany(String adminToken, String companyToken, String name) throws Exception {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("HR Lead");
        recruiter.setDesignation("Talent Partner");
        recruiter.setEmail("hr@company.com");
        recruiter.setPhone("+919876543210");

        CompanyProfileRequest req = new CompanyProfileRequest();
        req.setCompanyName(name);
        req.setIndustry("Software");
        req.setLocation("Bengaluru");
        req.setCompanySize(CompanySize.MEDIUM_201_1000);
        req.setContactEmail("contact@" + name.toLowerCase().replace(" ", "") + ".com");
        req.setRecruiterInfo(recruiter);

        MvcResult res = mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        long companyId = extractId(res);

        CompanyVerificationRequest verify = new CompanyVerificationRequest();
        verify.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify)))
                .andExpect(status().isOk());
        return companyId;
    }

    private long createAndVerifyStudent(String adminToken, String studentToken, String enrollment) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.90"));
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);

        StudentProfileRequest req = new StudentProfileRequest();
        req.setAcademicDetails(academic);

        MvcResult res = mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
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
        return studentId;
    }

    private long createOpenDrive(String adminToken, long companyId, String title) throws Exception {
        LocalDateTime now = LocalDateTime.now();
        PlacementDriveRequest req = new PlacementDriveRequest();
        req.setCompanyId(companyId);
        req.setJobTitle(title);
        req.setJobDescription("Develop cloud backend services.");
        req.setJobLocation("Bengaluru");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("18.00"));
        req.setMinCgpa(new BigDecimal("7.50"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(List.of("CSE", "IT", "CE", "ME", "EE"));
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

    private long extractId(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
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
            return loginAndExtractToken(email, "StrongPass@123");
        }
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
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
}
