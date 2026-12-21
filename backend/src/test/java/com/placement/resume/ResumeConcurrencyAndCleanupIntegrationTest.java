package com.placement.resume;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.resume.service.ResumeService;
import com.placement.resume.service.ResumeStorageService;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ResumeConcurrencyAndCleanupIntegrationTest {

    @TempDir
    static Path tempResumeStorage;

    @DynamicPropertySource
    static void registerStorageDir(DynamicPropertyRegistry registry) {
        registry.add("app.resume.storage-dir", () -> tempResumeStorage.toAbsolutePath().toString());
        registry.add("app.resume.max-file-size-bytes", () -> "5242880");
    }

    private static final byte[] PDF_BYTES = (
            "%PDF-1.4\n1 0 obj\n<< /Title (Resume Concurrency) >>\nendobj\n%%EOF\n"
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
    private ResumeService resumeService;
    @Autowired
    private ResumeStorageService resumeStorageService;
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

        if (Files.exists(tempResumeStorage)) {
            try (var walk = Files.walk(tempResumeStorage)) {
                walk.filter(p -> !p.equals(tempResumeStorage))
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
    void concurrentResumeReplacements_produceSingleActiveResumeAndSequentialVersions() throws Exception {
        String email = "conc.resume.it27@jecrc.ac.in";
        String token = registerVerifyLoginStudent("Concurrent Resume Student", email);
        long studentId = createStudentProfile(token, "23BCON901");

        // Initial upload -> version 1
        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(new MockMultipartFile("file", "v1.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isCreated());

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            int idx = i;
            tasks.add(() -> {
                ready.await(5, TimeUnit.SECONDS);
                MockMultipartFile file = new MockMultipartFile(
                        "file", "concurrent_" + idx + ".pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES
                );
                return mockMvc.perform(multipart("/api/v1/resumes/me")
                                .file(file)
                                .with(req -> {
                                    req.setMethod("PUT");
                                    return req;
                                })
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andReturn().getResponse().getStatus();
            });
        }

        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get(20, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(statuses).containsOnly(200);

        List<Resume> allVersions = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId);
        assertThat(allVersions).hasSize(1 + threads);
        assertThat(allVersions)
                .extracting(Resume::getVersionNumber)
                .containsExactly(6, 5, 4, 3, 2, 1);

        List<Resume> activeVersions = allVersions.stream().filter(Resume::isActive).toList();
        assertThat(activeVersions).hasSize(1);
        assertThat(activeVersions.getFirst().getVersionNumber()).isEqualTo(6);
        assertThat(countStoredPdfFiles()).isEqualTo(1 + threads);
    }

    @Test
    void concurrentInitialUploads_allowsOnlyOneActiveResumeAndLeavesNoOrphanedPdf() throws Exception {
        String email = "conc.init.cse27@jecrc.ac.in";
        String token = registerVerifyLoginStudent("Initial Upload Student", email);
        long studentId = createStudentProfile(token, "23BCON902");

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            int idx = i;
            tasks.add(() -> {
                ready.await(5, TimeUnit.SECONDS);
                MockMultipartFile file = new MockMultipartFile(
                        "file", "init_" + idx + ".pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES
                );
                return mockMvc.perform(multipart("/api/v1/resumes/me")
                                .file(file)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andReturn().getResponse().getStatus();
            });
        }

        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.countDown();

        int createdCount = 0;
        int conflictCount = 0;
        for (Future<Integer> future : futures) {
            int status = future.get(20, TimeUnit.SECONDS);
            if (status == 201) {
                createdCount++;
            } else if (status == 409) {
                conflictCount++;
            }
        }
        pool.shutdown();

        assertThat(createdCount).isEqualTo(1);
        assertThat(conflictCount).isEqualTo(threads - 1);
        assertThat(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId)).hasSize(1);
        assertThat(countStoredPdfFiles()).isEqualTo(1);
    }

    @Test
    void resumeUploadAndDeletion_cleanUpFilesOnlyAccordingToTransactionOutcome() throws Exception {
        String email = "tx.resume.it27@jecrc.ac.in";
        String token = registerVerifyLoginStudent("Tx Resume Student", email);
        long studentId = createStudentProfile(token, "23BCON903");
        long userId = userRepository.findByEmail(email).orElseThrow().getId();
        long adminId = createSuperAdmin("tx.resume.admin@college.edu");

        // 1. Upload rollback deletes newly created PDF on disk
        transactionTemplate.executeWithoutResult(status -> {
            resumeService.uploadResume(userId, new MockMultipartFile(
                    "file", "rolledback_upload.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES
            ));
            status.setRollbackOnly();
        });
        assertThat(resumeRepository.count()).isZero();
        assertThat(countStoredPdfFiles()).isZero();

        // 2. Successful commit keeps v1 and v2 on disk
        resumeService.uploadResume(userId, new MockMultipartFile(
                "file", "committed_v1.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES
        ));
        resumeService.replaceResume(userId, new MockMultipartFile(
                "file", "committed_v2.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES
        ));
        assertThat(resumeRepository.count()).isEqualTo(2);
        assertThat(countStoredPdfFiles()).isEqualTo(2);

        // 3. Replacement rollback cleans up newly stored v3 PDF and keeps v2 active
        transactionTemplate.executeWithoutResult(status -> {
            resumeService.replaceResume(userId, new MockMultipartFile(
                    "file", "rolledback_v3.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES
            ));
            status.setRollbackOnly();
        });
        assertThat(resumeRepository.count()).isEqualTo(2);
        assertThat(resumeRepository.findByStudentIdAndActiveTrue(studentId).orElseThrow().getVersionNumber())
                .isEqualTo(2);
        assertThat(countStoredPdfFiles()).isEqualTo(2);

        // 4. Delete current resume rollback preserves v2 file on disk
        String v2Key = resumeRepository.findByStudentIdAndActiveTrue(studentId).orElseThrow().getStorageKey();
        transactionTemplate.executeWithoutResult(status -> {
            resumeService.deleteCurrentResumeForStudent(userId);
            status.setRollbackOnly();
        });
        assertThat(resumeRepository.count()).isEqualTo(2);
        assertThat(Files.exists(resumeStorageService.getRootLocation().resolve(v2Key))).isTrue();
        assertThat(countStoredPdfFiles()).isEqualTo(2);

        // 5. Committed delete current removes v2 file after commit and leaves v1 intact
        transactionTemplate.executeWithoutResult(status -> resumeService.deleteCurrentResumeForStudent(userId));
        assertThat(resumeRepository.count()).isEqualTo(1);
        assertThat(Files.exists(resumeStorageService.getRootLocation().resolve(v2Key))).isFalse();
        assertThat(countStoredPdfFiles()).isEqualTo(1);

        // 6. Admin deleteAll rollback preserves v1 file on disk; commit removes it
        String v1Key = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId).getFirst().getStorageKey();
        transactionTemplate.executeWithoutResult(status -> {
            resumeService.deleteAllResumesByStudentId(adminId, studentId);
            status.setRollbackOnly();
        });
        assertThat(resumeRepository.count()).isEqualTo(1);
        assertThat(Files.exists(resumeStorageService.getRootLocation().resolve(v1Key))).isTrue();

        transactionTemplate.executeWithoutResult(status -> resumeService.deleteAllResumesByStudentId(adminId, studentId));
        assertThat(resumeRepository.count()).isZero();
        assertThat(Files.exists(resumeStorageService.getRootLocation().resolve(v1Key))).isFalse();
        assertThat(countStoredPdfFiles()).isZero();
    }

    private long countStoredPdfFiles() throws Exception {
        if (!Files.exists(tempResumeStorage)) {
            return 0L;
        }
        try (var stream = Files.walk(tempResumeStorage)) {
            return stream.filter(Files::isRegularFile).count();
        }
    }

    private long createSuperAdmin(String email) {
        User admin = new User();
        admin.setFullName("Super Admin");
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        admin.setEmailVerified(true);
        return userRepository.saveAndFlush(admin).getId();
    }

    private String registerVerifyLoginStudent(String fullName, String email) throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName(fullName);
        req.setEmail(email);
        req.setPassword("StrongPass@123");
        req.setRole(UserRole.STUDENT);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        VerifyEmailRequest verifyReq = new VerifyEmailRequest();
        verifyReq.setEmail(email);
        verifyReq.setOtp(mailSender.getLatestOtpFor(email));
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk());

        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail(email);
        loginReq.setPassword("StrongPass@123");
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(loginRes.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private long createStudentProfile(String studentToken, String enrollment) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC Foundation");
        academic.setCourse("B.Tech");
        academic.setBranch("IT");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.80"));
        academic.setActiveBacklogs(0);

        StudentProfileRequest req = new StudentProfileRequest();
        req.setAcademicDetails(academic);

        MvcResult res = mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
}
