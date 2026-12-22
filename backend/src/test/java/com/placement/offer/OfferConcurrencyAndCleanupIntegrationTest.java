package com.placement.offer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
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
import com.placement.common.exception.BadRequestException;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.dto.CreateOfferRequest;
import com.placement.offer.dto.OfferResponse;
import com.placement.offer.dto.UpdateOfferRequest;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.offer.service.OfferLetterStorageService;
import com.placement.offer.service.OfferService;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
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
class OfferConcurrencyAndCleanupIntegrationTest {

    @TempDir
    static Path tempLetterStorage;

    @DynamicPropertySource
    static void registerOfferStorage(DynamicPropertyRegistry registry) {
        registry.add("app.offer.letter-storage-dir", () -> tempLetterStorage.toAbsolutePath().toString());
        registry.add("app.offer.max-letter-file-size-bytes", () -> "5242880");
    }

    private static final byte[] PDF_V1 = (
            "%PDF-1.4\n1 0 obj\n<< /Title (Offer Letter V1) >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    private static final byte[] PDF_V2 = (
            "%PDF-1.5\n1 0 obj\n<< /Title (Offer Letter V2) >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private OfferService offerService;
    @Autowired
    private OfferLetterStorageService letterStorageService;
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
        mailSender.clear();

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
    void concurrentDraftUpdateVsRelease_serializesAndBlocksStaleDraftEdit() throws Exception {
        Fixture f = setupSelectedApplication("draft_release");
        OfferResponse draft = offerService.createOfferByCompany(f.coUserId(), buildCreateReq(f.appId()));

        CountDownLatch lockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<Void> releaseFuture = pool.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                offerService.releaseOfferByCompany(f.coUserId(), draft.getId());
                lockHeld.countDown();
                sleepQuietly(150);
            });
            return null;
        });

        assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();

        Future<Boolean> staleUpdateBlocked = pool.submit(() -> {
            UpdateOfferRequest updateReq = buildCreateReq(f.appId());
            updateReq.setCtcLpa(new BigDecimal("25.00"));
            try {
                offerService.updateDraftOfferByCompany(f.coUserId(), draft.getId(), updateReq);
                return false;
            } catch (BadRequestException ex) {
                return ex.getMessage().contains("DRAFT");
            }
        });

        releaseFuture.get(10, TimeUnit.SECONDS);
        assertThat(staleUpdateBlocked.get(10, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        Offer persisted = offerRepository.findById(draft.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(OfferStatus.PENDING);
        assertThat(persisted.getCtcLpa()).isEqualByComparingTo("18.50");
    }

    @Test
    void offerLetterReplacement_preservesExistingPdfOnRollbackAndDeletesAfterCommit() throws Exception {
        Fixture f = setupSelectedApplication("letter_replace");
        OfferResponse draft = offerService.createOfferByAdmin(f.adminUserId(), buildCreateReq(f.appId()));

        offerService.uploadOfferLetterByAdmin(f.adminUserId(), draft.getId(), new MockMultipartFile(
                "file", "offer_v1.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_V1
        ));
        String v1Key = offerRepository.findById(draft.getId()).orElseThrow().getOfferLetterStorageKey();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(v1Key))).isTrue();
        assertThat(countStoredOfferLetters()).isEqualTo(1);

        // Replacement rollback preserves v1 PDF and cleans up newly written v2 PDF
        transactionTemplate.executeWithoutResult(status -> {
            offerService.uploadOfferLetterByAdmin(f.adminUserId(), draft.getId(), new MockMultipartFile(
                    "file", "offer_v2.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_V2
            ));
            status.setRollbackOnly();
        });

        Offer afterRollback = offerRepository.findById(draft.getId()).orElseThrow();
        assertThat(afterRollback.getOfferLetterStorageKey()).isEqualTo(v1Key);
        assertThat(afterRollback.getOfferLetterOriginalFilename()).isEqualTo("offer_v1.pdf");
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(v1Key))).isTrue();
        assertThat(countStoredOfferLetters()).isEqualTo(1);

        // Committed replacement deletes v1 PDF after commit and retains v2 PDF
        offerService.uploadOfferLetterByAdmin(f.adminUserId(), draft.getId(), new MockMultipartFile(
                "file", "offer_v2.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_V2
        ));
        String v2Key = offerRepository.findById(draft.getId()).orElseThrow().getOfferLetterStorageKey();
        assertThat(v2Key).isNotEqualTo(v1Key);
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(v1Key))).isFalse();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(v2Key))).isTrue();
        assertThat(countStoredOfferLetters()).isEqualTo(1);
    }

    @Test
    void draftOfferDeletion_preservesPdfOnRollbackAndDeletesAfterCommit() throws Exception {
        Fixture f = setupSelectedApplication("draft_delete");
        OfferResponse draft = offerService.createOfferByAdmin(f.adminUserId(), buildCreateReq(f.appId()));

        offerService.uploadOfferLetterByAdmin(f.adminUserId(), draft.getId(), new MockMultipartFile(
                "file", "draft_letter.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_V1
        ));
        String storageKey = offerRepository.findById(draft.getId()).orElseThrow().getOfferLetterStorageKey();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isTrue();

        // Rollback preserves both DB row and PDF on disk
        transactionTemplate.executeWithoutResult(status -> {
            offerService.deleteDraftOfferByAdmin(f.adminUserId(), draft.getId());
            status.setRollbackOnly();
        });
        assertThat(offerRepository.existsById(draft.getId())).isTrue();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isTrue();

        // Commit deletes both DB row and PDF on disk
        offerService.deleteDraftOfferByAdmin(f.adminUserId(), draft.getId());
        assertThat(offerRepository.existsById(draft.getId())).isFalse();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isFalse();
        assertThat(countStoredOfferLetters()).isZero();
    }

    @Test
    void companyDraftOfferDeletion_preservesPdfOnRollbackAndDeletesAfterCommit() throws Exception {
        Fixture f = setupSelectedApplication("co_draft_delete");
        OfferResponse draft = offerService.createOfferByCompany(f.coUserId(), buildCreateReq(f.appId()));

        offerService.uploadOfferLetterByCompany(
                f.coUserId(),
                draft.getId(),
                new MockMultipartFile("file", "co_draft_letter.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_V1)
        );
        String storageKey = offerRepository.findById(draft.getId()).orElseThrow().getOfferLetterStorageKey();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isTrue();

        // Rollback preserves both DB row and physical PDF
        transactionTemplate.executeWithoutResult(status -> {
            offerService.deleteDraftOfferByCompany(f.coUserId(), draft.getId());
            status.setRollbackOnly();
        });
        assertThat(offerRepository.existsById(draft.getId())).isTrue();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isTrue();

        // Commit removes both DB row and physical PDF
        offerService.deleteDraftOfferByCompany(f.coUserId(), draft.getId());
        assertThat(offerRepository.existsById(draft.getId())).isFalse();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isFalse();
        assertThat(countStoredOfferLetters()).isZero();
    }

    @Test
    void expiryVsAcceptRejectWithdraw_neverEmitsFalseExpiryNotification() throws Exception {
        runExpiryAfterConcurrentTransitionTest("exp_race_accept", (fx, offerId) ->
                offerService.acceptOffer(fx.studentUserId(), offerId, null), OfferStatus.ACCEPTED);
        cleanDbAndStorage();

        runExpiryAfterConcurrentTransitionTest("exp_race_reject", (fx, offerId) ->
                offerService.rejectOffer(fx.studentUserId(), offerId, null), OfferStatus.REJECTED);
        cleanDbAndStorage();

        runExpiryAfterConcurrentTransitionTest("exp_race_withdraw", (fx, offerId) ->
                offerService.withdrawOfferByAdmin(fx.adminUserId(), offerId, null), OfferStatus.WITHDRAWN);
        cleanDbAndStorage();

        // Reverse race: expiry holds lock and transitions first -> concurrent accept/reject/withdraw rejected cleanly
        Fixture fx = setupSelectedApplication("exp_wins");
        long offerId = createOverduePendingOffer(fx);
        notificationRepository.deleteAllInBatch();

        CountDownLatch expiryLockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<Integer> expiryFuture = pool.submit(() -> transactionTemplate.execute(status -> {
            int count = offerService.expirePendingOffers();
            expiryLockHeld.countDown();
            sleepQuietly(150);
            return count;
        }));

        assertThat(expiryLockHeld.await(5, TimeUnit.SECONDS)).isTrue();
        Future<Boolean> lateAcceptBlocked = pool.submit(() -> {
            try {
                offerService.acceptOffer(fx.studentUserId(), offerId, null);
                return false;
            } catch (BadRequestException ex) {
                return ex.getMessage().contains("expired");
            }
        });

        assertThat(expiryFuture.get(10, TimeUnit.SECONDS)).isEqualTo(1);
        assertThat(lateAcceptBlocked.get(10, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        assertThat(offerRepository.findById(offerId).orElseThrow().getStatus()).isEqualTo(OfferStatus.EXPIRED);
        var expiryNotifications = notificationRepository.findAll().stream()
                .filter(n -> n.getNotificationType() == NotificationType.OFFER_EXPIRED)
                .toList();
        assertThat(expiryNotifications).hasSize(3);
        assertThat(expiryNotifications)
                .extracting(n -> n.getEventKey())
                .containsOnly("OFFER:" + offerId + ":EXPIRED");
    }

    @Test
    void concurrentExpirySchedulers_publishExactlyOneExpiryNotification() throws Exception {
        Fixture f = setupSelectedApplication("exp_once");
        long offerId = createOverduePendingOffer(f);
        notificationRepository.deleteAllInBatch();

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.await(5, TimeUnit.SECONDS);
                return offerService.expirePendingOffers();
            });
        }

        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.countDown();

        int totalTransitioned = 0;
        for (Future<Integer> future : futures) {
            totalTransitioned += future.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(totalTransitioned).isEqualTo(1);
        assertThat(offerRepository.findById(offerId).orElseThrow().getStatus()).isEqualTo(OfferStatus.EXPIRED);
        var expiryNotifications = notificationRepository.findAll().stream()
                .filter(n -> n.getNotificationType() == NotificationType.OFFER_EXPIRED)
                .toList();
        assertThat(expiryNotifications).hasSize(3);
        assertThat(expiryNotifications)
                .extracting(n -> n.getEventKey())
                .containsOnly("OFFER:" + offerId + ":EXPIRED");
    }

    private void runExpiryAfterConcurrentTransitionTest(
            String suffix,
            TransitionAction action,
            OfferStatus expectedFinalStatus
    ) throws Exception {
        Fixture fx = setupSelectedApplication(suffix);
        OfferResponse created = offerService.createOfferByAdmin(fx.adminUserId(), buildCreateReq(fx.appId()));
        offerService.releaseOfferByAdmin(fx.adminUserId(), created.getId());
        Offer offer = offerRepository.findById(created.getId()).orElseThrow();
        offer.setOfferExpiryDate(LocalDateTime.now().plusNanos(200_000_000L));
        offerRepository.saveAndFlush(offer);
        notificationRepository.deleteAllInBatch();

        CountDownLatch lockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<Void> actionFuture = pool.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                action.execute(fx, offer.getId());
                lockHeld.countDown();
                sleepQuietly(400);
            });
            return null;
        });

        assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();
        sleepQuietly(250); // Now past offerExpiryDate while actionFuture still holds Student lock!

        Future<Integer> expiryFuture = pool.submit(() -> offerService.expirePendingOffers());

        actionFuture.get(10, TimeUnit.SECONDS);
        int expiredCount = expiryFuture.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(expiredCount).isZero();
        assertThat(offerRepository.findById(offer.getId()).orElseThrow().getStatus()).isEqualTo(expectedFinalStatus);
        long expiryNotifications = notificationRepository.findAll().stream()
                .filter(n -> n.getNotificationType() == NotificationType.OFFER_EXPIRED)
                .count();
        assertThat(expiryNotifications).isZero();
    }

    private long createOverduePendingOffer(Fixture fx) {
        OfferResponse created = offerService.createOfferByAdmin(fx.adminUserId(), buildCreateReq(fx.appId()));
        offerService.releaseOfferByAdmin(fx.adminUserId(), created.getId());
        Offer offer = offerRepository.findById(created.getId()).orElseThrow();
        offer.setOfferExpiryDate(LocalDateTime.now().minusMinutes(5));
        offerRepository.saveAndFlush(offer);
        return offer.getId();
    }

    private Fixture setupSelectedApplication(String suffix) throws Exception {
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

        String coEmail = "hr." + suffix + "@acme.com";
        String coToken = registerAndToken("Acme HR", coEmail, UserRole.COMPANY);
        long companyId = createAndVerifyCompany(adminToken, coToken, "Acme " + suffix, coEmail);
        long coUserId = userRepository.findByEmail(coEmail).orElseThrow().getId();

        String studentEmail = "stud." + suffix + ".it27@jecrc.ac.in";
        String studentToken = registerAndToken("Student " + suffix, studentEmail, UserRole.STUDENT);
        long studentUserId = userRepository.findByEmail(studentEmail).orElseThrow().getId();
        createAndVerifyStudent(adminToken, studentToken, "23BCON_" + suffix);

        long driveId = createOpenDrive(adminToken, companyId, "Role " + suffix);
        long appId = applyToDrive(studentToken, driveId);

        for (ApplicationStatus next : List.of(
                ApplicationStatus.UNDER_REVIEW, ApplicationStatus.SHORTLISTED, ApplicationStatus.SELECTED
        )) {
            UpdateApplicationStatusRequest req = new UpdateApplicationStatusRequest();
            req.setStatus(next);
            mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", appId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk());
        }
        notificationRepository.deleteAllInBatch();
        return new Fixture(admin.getId(), coUserId, studentUserId, appId);
    }

    private CreateOfferRequest buildCreateReq(long appId) {
        CreateOfferRequest req = new CreateOfferRequest();
        req.setApplicationId(appId);
        req.setJobTitle("Backend Engineer");
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setWorkLocation("Bengaluru");
        req.setCtcLpa(new BigDecimal("18.50"));
        req.setBaseSalary(new BigDecimal("1500000.00"));
        req.setJoiningBonus(new BigDecimal("100000.00"));
        req.setPerformanceBonus(new BigDecimal("100000.00"));
        req.setOfferExpiryDate(LocalDateTime.now().plusDays(7));
        req.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        req.setRecruiterRemarks("Offer remarks");
        return req;
    }

    private long countStoredOfferLetters() throws Exception {
        if (!Files.exists(tempLetterStorage)) {
            return 0L;
        }
        try (var stream = Files.walk(tempLetterStorage)) {
            return stream.filter(Files::isRegularFile).count();
        }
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
        req.setLocation("Bengaluru");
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
        academic.setCgpa(new BigDecimal("8.90"));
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
        req.setJobLocation("Bengaluru");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("18.00"));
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

    @FunctionalInterface
    private interface TransitionAction {
        void execute(Fixture fixture, long offerId);
    }

    private record Fixture(long adminUserId, long coUserId, long studentUserId, long appId) {
    }
}
