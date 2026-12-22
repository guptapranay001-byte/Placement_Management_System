package com.placement.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RefreshTokenRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.ResendOtpRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.EmailVerificationOtp;
import com.placement.auth.entity.Institution;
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
import com.placement.resume.repository.ResumeRepository;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AuthModulePhase3IntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private CapturingTestMailSender mailSender;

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
    void cleanDatabase() {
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
    void studentRegistrationVerificationAndLoginLifecycle_enforcesSecurityAndPreservesInstitution() throws Exception {
        String email = "pranay.gupta.it27@jecrc.ac.in";
        RegisterRequest regReq = new RegisterRequest();
        regReq.setFullName("Pranay Gupta");
        regReq.setEmail(email);
        regReq.setPassword("StudentPass@123");
        regReq.setRole(UserRole.STUDENT);

        // 1. Registration stores pending user + salted hash, emits no JWTs
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.verificationRequired").value(true))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.data.user.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.user.branch").value("IT"))
                .andExpect(jsonPath("$.data.user.emailVerified").value(false));

        assertThat(refreshTokenRepository.count()).isZero();
        String capturedOtp = mailSender.getLatestOtpFor(email);
        assertThat(capturedOtp).matches("^\\d{6}$");

        User pendingUser = userRepository.findByEmail(email).orElseThrow();
        EmailVerificationOtp otpEntity = otpRepository.findByUserId(pendingUser.getId()).orElseThrow();
        assertThat(otpEntity.getOtpHash()).isNotBlank().isNotEqualTo(capturedOtp);
        assertThat(otpEntity.getOtpSalt()).isNotBlank();

        // 2. Duplicate registration for same unverified student rejects without replacing password
        RegisterRequest duplicateReq = new RegisterRequest();
        duplicateReq.setFullName("Attacker");
        duplicateReq.setEmail(email);
        duplicateReq.setPassword("HijackPass@999");
        duplicateReq.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("If this email is eligible for registration, a 6-digit verification OTP has been sent to your email."))
                .andExpect(jsonPath("$.data.verificationRequired").value(true))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.data.user").doesNotExist());

        // No duplicate user created and no extra OTP sent
        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(mailSender.getSentCount()).isEqualTo(1);

        // Original password hash unchanged
        User stillOriginal = userRepository.findById(pendingUser.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("StudentPass@123", stillOriginal.getPassword())).isTrue();

        // 3. Unverified student login checks password before verification state
        LoginRequest badPassword = new LoginRequest();
        badPassword.setEmail(email);
        badPassword.setPassword("HijackPass@999");
        badPassword.setExpectedRole(UserRole.STUDENT);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badPassword)))
                .andExpect(status().isUnauthorized());

        LoginRequest unverifiedLogin = new LoginRequest();
        unverifiedLogin.setEmail(email);
        unverifiedLogin.setPassword("StudentPass@123");
        unverifiedLogin.setExpectedRole(UserRole.STUDENT);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unverifiedLogin)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Email verification required")));

        assertThat(refreshTokenRepository.count()).isZero();

        // 4. Verify with valid 6-digit OTP -> succeeds WITHOUT issuing tokens
        VerifyEmailRequest verifyReq = new VerifyEmailRequest();
        verifyReq.setEmail(email);
        verifyReq.setOtp(capturedOtp);
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true))
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.branch").value("IT"))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist());

        EmailVerificationOtp verifiedOtpEntity = otpRepository.findByUserId(pendingUser.getId()).orElseThrow();
        assertThat(verifiedOtpEntity.getOtpHash()).isNull();
        assertThat(verifiedOtpEntity.getOtpSalt()).isNull();
        assertThat(verifiedOtpEntity.getExpiresAt()).isNull();
        assertThat(verifiedOtpEntity.getVerifiedAt()).isNotNull();

        // OTP reuse rejected
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isBadRequest());

        // 5. Verified student logs in normally and accesses protected endpoints
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unverifiedLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.emailVerified").value(true))
                .andExpect(jsonPath("$.data.user.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.user.branch").value("IT"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String accessToken = loginJson.path("data").path("accessToken").asText();
        String refreshToken = loginJson.path("data").path("refreshToken").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.branch").value("IT"))
                .andExpect(jsonPath("$.data.emailVerified").value(true));

        // 6. If verification flag is revoked in DB, both JWT access and refresh token rotation reject
        User revokeCheck = userRepository.findById(pendingUser.getId()).orElseThrow();
        revokeCheck.setEmailVerified(false);
        userRepository.save(revokeCheck);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());

        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(refreshToken);
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void smtpFailureOnStudentRegistration_preservesPendingAccountAndAllowsResendRetry() throws Exception {
        String email = "ananya.cse27@jecrc.ac.in";
        mailSender.failNextFor(email);

        RegisterRequest regReq = new RegisterRequest();
        regReq.setFullName("Ananya Jain");
        regReq.setEmail(email);
        regReq.setPassword("StudentPass@123");
        regReq.setRole(UserRole.STUDENT);

        // Returns 503 instead of falsely succeeding or issuing tokens
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        assertThat(refreshTokenRepository.count()).isZero();
        User pending = userRepository.findByEmail(email).orElseThrow();
        assertThat(pending.isEmailVerified()).isFalse();
        assertThat(pending.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(pending.getBranch()).isEqualTo(DepartmentBranch.CSE);

        // Resend works immediately since SMTP failure cleared cooldown penalty
        ResendOtpRequest resendReq = new ResendOtpRequest();
        resendReq.setEmail(email);
        mockMvc.perform(post("/api/v1/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sent").value(true));

        String freshOtp = mailSender.getLatestOtpFor(email);
        assertThat(freshOtp).matches("^\\d{6}$");

        VerifyEmailRequest verifyReq = new VerifyEmailRequest();
        verifyReq.setEmail(email);
        verifyReq.setOtp(freshOtp);
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.branch").value("CSE"));
    }

    @Test
    void companyAndAdminAuthFlows_remainUnchanged() throws Exception {
        RegisterRequest coReq = new RegisterRequest();
        coReq.setFullName("Recruiter HR");
        coReq.setEmail("hr@acme-p3.com");
        coReq.setPassword("CompanyPass@123");
        coReq.setRole(UserRole.COMPANY);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(coReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.verificationRequired").value(false));

        User admin = new User();
        admin.setFullName("Placement Admin");
        admin.setEmail("admin.p3@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        admin.setEmailVerified(true);
        userRepository.save(admin);

        LoginRequest adminLogin = new LoginRequest();
        adminLogin.setEmail("admin.p3@college.edu");
        adminLogin.setPassword("AdminPass@123");
        adminLogin.setExpectedPortal(com.placement.auth.dto.LoginPortal.ADMIN);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    void concurrentVerifyAttemptsAndResends_enforceAtomicLimitsAndCooldowns() throws Exception {
        String email = "concurrent.cse27@jecrc.ac.in";
        RegisterRequest regReq = new RegisterRequest();
        regReq.setFullName("Concurrent Student");
        regReq.setEmail(email);
        regReq.setPassword("StudentPass@123");
        regReq.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated());

        // Clear initial lastSentAt to simulate cooldown already elapsed before concurrent resend test
        User user = userRepository.findByEmail(email).orElseThrow();
        EmailVerificationOtp otpRecord = otpRepository.findByUserId(user.getId()).orElseThrow();
        otpRecord.setLastSentAt(Instant.now().minusSeconds(120));
        otpRepository.save(otpRecord);

        int sentBeforeResend = mailSender.getSentCount();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch ready = new CountDownLatch(1);

        List<Callable<Integer>> resendTasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            resendTasks.add(() -> {
                ready.await(5, TimeUnit.SECONDS);
                ResendOtpRequest req = new ResendOtpRequest();
                req.setEmail(email);
                return mockMvc.perform(post("/api/v1/auth/resend-otp")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                        .andReturn().getResponse().getStatus();
            });
        }

        List<Future<Integer>> resendFutures = new ArrayList<>();
        for (Callable<Integer> task : resendTasks) {
            resendFutures.add(pool.submit(task));
        }
        ready.countDown();

        int resendOk = 0;
        int resendTooMany = 0;
        for (Future<Integer> future : resendFutures) {
            int code = future.get(10, TimeUnit.SECONDS);
            if (code == 200) resendOk++;
            if (code == 429) resendTooMany++;
        }

        assertThat(resendOk).isEqualTo(1);
        assertThat(resendTooMany).isEqualTo(4);
        assertThat(mailSender.getSentCount() - sentBeforeResend).isEqualTo(1);

        // Concurrent wrong verification attempts never allow > 5 counted failures or pass
        CountDownLatch verifyLatch = new CountDownLatch(1);
        List<Future<Integer>> verifyFutures = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            verifyFutures.add(pool.submit(() -> {
                verifyLatch.await(5, TimeUnit.SECONDS);
                VerifyEmailRequest req = new VerifyEmailRequest();
                req.setEmail(email);
                req.setOtp("000000".equals(mailSender.getLatestOtpFor(email)) ? "999999" : "000000");
                return mockMvc.perform(post("/api/v1/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                        .andReturn().getResponse().getStatus();
            }));
        }
        verifyLatch.countDown();

        int okCount = 0;
        int lockedCount = 0;
        for (Future<Integer> future : verifyFutures) {
            int status = future.get(10, TimeUnit.SECONDS);
            if (status == 200) okCount++;
            if (status == 429) lockedCount++;
        }
        pool.shutdown();

        assertThat(okCount).isZero();
        assertThat(lockedCount).isGreaterThanOrEqualTo(3);

        EmailVerificationOtp afterVerifyFlood = otpRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(afterVerifyFlood.getAttemptCount()).isLessThanOrEqualTo(5);
        assertThat(afterVerifyFlood.getOtpHash()).isNull();
    }
}
