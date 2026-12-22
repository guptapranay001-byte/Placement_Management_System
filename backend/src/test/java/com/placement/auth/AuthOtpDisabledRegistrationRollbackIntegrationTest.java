package com.placement.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.RegisterRequest;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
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
@TestPropertySource(properties = {
        "app.auth.otp.verification-required=false",
        "spring.mail.host="
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AuthOtpDisabledRegistrationRollbackIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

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
    }

    @Test
    void otpDisabledStudentRegistration_rollsBackUserWhenRefreshTokenPersistenceFails() throws Exception {
        doThrow(new IllegalStateException("Simulated refresh token write error"))
                .when(refreshTokenService).issueToken(any(User.class));

        RegisterRequest request = new RegisterRequest();
        request.setFullName("Rollback Student");
        request.setEmail("rollback.student.it27@jecrc.ac.in");
        request.setPassword("StudentPass@123");
        request.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isInternalServerError());

        assertThat(userRepository.count()).isZero();
        assertThat(refreshTokenRepository.count()).isZero();
        assertThat(otpRepository.count()).isZero();

        // Retry succeeds once token issuance recovers (no partial user left behind)
        reset(refreshTokenService);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.verificationRequired").value(false));

        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(refreshTokenRepository.count()).isEqualTo(1);
        assertThat(otpRepository.count()).isZero();
    }

    @Test
    void otpDisabledStudentRegistration_rollsBackUserWhenJwtIssuanceFails() throws Exception {
        doThrow(new IllegalStateException("Simulated JWT signing error"))
                .when(jwtService).generateAccessToken(any(UserPrincipal.class));

        RegisterRequest request = new RegisterRequest();
        request.setFullName("JWT Fail Student");
        request.setEmail("jwtfail.student.cse27@jecrc.ac.in");
        request.setPassword("StudentPass@123");
        request.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isInternalServerError());

        assertThat(userRepository.count()).isZero();
        assertThat(refreshTokenRepository.count()).isZero();
        assertThat(otpRepository.count()).isZero();
    }

    @Test
    void concurrentDuplicateOtpDisabledStudentRegistration_allowsExactlyOneSuccess() throws Exception {
        int threads = 6;
        String email = "direct.race.ece27@jecrc.ac.in";
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(1);
        List<Callable<MvcResult>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.await(5, TimeUnit.SECONDS);
                RegisterRequest req = new RegisterRequest();
                req.setFullName("Direct Race Student");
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
}
