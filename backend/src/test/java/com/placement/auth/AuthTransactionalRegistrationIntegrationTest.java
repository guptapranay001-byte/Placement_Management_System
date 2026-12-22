package com.placement.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.ResendOtpRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.auth.service.RefreshTokenService;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import com.placement.student.repository.StudentRepository;
import com.placement.support.CapturingTestMailSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AuthTransactionalRegistrationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private CapturingTestMailSender mailSender;

    @MockitoSpyBean
    private RefreshTokenService refreshTokenService;
    @MockitoSpyBean
    private JwtService jwtService;

    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private NotificationAnnouncementRepository announcementRepository;
    @Autowired
    private AttendanceRepository attendanceRepository;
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
    void cleanState() {
        reset(refreshTokenService, jwtService);
        notificationRepository.deleteAllInBatch();
        announcementRepository.deleteAllInBatch();
        attendanceRepository.deleteAllInBatch();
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
    void companyRegistration_rollsBackUserWhenRefreshTokenPersistenceFails() throws Exception {
        doThrow(new IllegalStateException("Simulated refresh token persistence failure"))
                .when(refreshTokenService).issueToken(any(User.class));

        RegisterRequest request = new RegisterRequest();
        request.setFullName("Rollback HR");
        request.setEmail("rollback-company@acme.com");
        request.setPassword("CompanyPass@123");
        request.setRole(UserRole.COMPANY);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isInternalServerError());

        assertThat(userRepository.count()).isZero();
        assertThat(refreshTokenRepository.count()).isZero();
        assertThat(otpRepository.count()).isZero();

        // Retry with the same email succeeds once token persistence recovers
        reset(refreshTokenService);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty());

        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(refreshTokenRepository.count()).isEqualTo(1);
    }

    @Test
    void companyRegistration_rollsBackUserWhenJwtGenerationFails() throws Exception {
        doThrow(new IllegalStateException("Simulated JWT generation failure"))
                .when(jwtService).generateAccessToken(any(UserPrincipal.class));

        RegisterRequest request = new RegisterRequest();
        request.setFullName("JWT Failure HR");
        request.setEmail("jwt-fail-company@acme.com");
        request.setPassword("CompanyPass@123");
        request.setRole(UserRole.COMPANY);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isInternalServerError());

        assertThat(userRepository.count()).isZero();
        assertThat(refreshTokenRepository.count()).isZero();
        assertThat(otpRepository.count()).isZero();
    }

    @Test
    void concurrentDuplicateCompanyRegistration_allowsExactlyOneSuccessAndCleanConflicts() throws Exception {
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(1);
        List<Callable<MvcResult>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.await(5, TimeUnit.SECONDS);
                RegisterRequest req = new RegisterRequest();
                req.setFullName("Concurrent Acme HR");
                req.setEmail("concurrent.hr@acme-race.com");
                req.setPassword("CompanyPass@123");
                req.setRole(UserRole.COMPANY);
                return mockMvc.perform(post("/api/v1/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                        .andReturn();
            });
        }

        List<Future<MvcResult>> futures = new ArrayList<>();
        for (Callable<MvcResult> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.countDown();

        int createdCount = 0;
        int conflictCount = 0;
        for (Future<MvcResult> future : futures) {
            MvcResult result = future.get(15, TimeUnit.SECONDS);
            int status = result.getResponse().getStatus();
            if (status == 201) {
                createdCount++;
            } else if (status == 409) {
                conflictCount++;
                String body = result.getResponse().getContentAsString();
                assertThat(objectMapper.readTree(body).path("message").asText())
                        .isEqualTo("Unable to complete registration with the provided details.");
            }
        }
        pool.shutdown();

        assertThat(createdCount).isEqualTo(1);
        assertThat(conflictCount).isEqualTo(threads - 1);
        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(refreshTokenRepository.count()).isEqualTo(1);
        assertThat(otpRepository.count()).isZero();
    }

    @Test
    void concurrentDuplicateOtpStudentRegistration_allowsExactlyOnePendingAccountWithoutPartialRecords() throws Exception {
        int threads = 6;
        String email = "concurrent.student.it27@jecrc.ac.in";
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(1);
        List<Callable<MvcResult>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.await(5, TimeUnit.SECONDS);
                RegisterRequest req = new RegisterRequest();
                req.setFullName("Concurrent Student");
                req.setEmail(email);
                req.setPassword("StudentPass@123");
                req.setRole(UserRole.STUDENT);
                return mockMvc.perform(post("/api/v1/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                        .andReturn();
            });
        }

        List<Future<MvcResult>> futures = new ArrayList<>();
        for (Callable<MvcResult> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.countDown();

        int createdWithUserCount = 0;
        int suppressedDuplicateCount = 0;
        for (Future<MvcResult> future : futures) {
            MvcResult result = future.get(15, TimeUnit.SECONDS);
            assertThat(result.getResponse().getStatus()).isEqualTo(201);
            var root = objectMapper.readTree(result.getResponse().getContentAsString());
            assertThat(root.path("data").path("verificationRequired").asBoolean()).isTrue();
            assertThat(root.path("data").path("accessToken").isMissingNode() || root.path("data").path("accessToken").isNull()).isTrue();
            if (root.path("data").hasNonNull("user")) {
                createdWithUserCount++;
            } else {
                suppressedDuplicateCount++;
            }
        }
        pool.shutdown();

        assertThat(createdWithUserCount).isEqualTo(1);
        assertThat(suppressedDuplicateCount).isEqualTo(threads - 1);
        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(otpRepository.count()).isEqualTo(1);
        assertThat(refreshTokenRepository.count()).isZero();
        assertThat(mailSender.getSentCount()).isEqualTo(1);
    }

    @Test
    void otpDeliveryFailureDuringStudentRegistration_preservesPendingUserAndSupportsResendRetry() throws Exception {
        String email = "otp-retry.cse27@jecrc.ac.in";
        mailSender.failNextFor(email);

        RegisterRequest regReq = new RegisterRequest();
        regReq.setFullName("Retry Student");
        regReq.setEmail(email);
        regReq.setPassword("StudentPass@123");
        regReq.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isServiceUnavailable());

        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(otpRepository.count()).isEqualTo(1);
        assertThat(refreshTokenRepository.count()).isZero();

        User pending = userRepository.findByEmail(email).orElseThrow();
        assertThat(pending.isEmailVerified()).isFalse();
        assertThat(pending.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(pending.getBranch()).isEqualTo(DepartmentBranch.CSE);

        ResendOtpRequest resendReq = new ResendOtpRequest();
        resendReq.setEmail(email);
        mockMvc.perform(post("/api/v1/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sent").value(true));

        VerifyEmailRequest verifyReq = new VerifyEmailRequest();
        verifyReq.setEmail(email);
        verifyReq.setOtp(mailSender.getLatestOtpFor(email));
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true));
    }
}
