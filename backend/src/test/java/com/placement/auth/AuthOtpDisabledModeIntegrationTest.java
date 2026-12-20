package com.placement.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.entity.DepartmentBranch;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.auth.otp.verification-required=false",
        "spring.mail.host="
})
@Transactional
class AuthOtpDisabledModeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;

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
    void cleanDb() {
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
    void corsPreflight_succeedsFor5173And5174() throws Exception {
        for (String origin : new String[]{"http://localhost:5173", "http://localhost:5174"}) {
            mockMvc.perform(options("/api/v1/auth/register")
                            .header(HttpHeaders.ORIGIN, origin)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin));
        }
    }

    @Test
    void studentRegistrationWithoutSmtp_succeedsForFoundationWithBranchAndRejectsUniversityWhenDisabled() throws Exception {
        // JECRC Foundation
        RegisterRequest foundationReq = new RegisterRequest();
        foundationReq.setFullName("Pranay Gupta");
        foundationReq.setEmail("pranay.gupta.it27@jecrc.ac.in");
        foundationReq.setPassword("StudentPass@123");
        foundationReq.setRole(UserRole.STUDENT);

        MvcResult foundationRes = mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5174")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(foundationReq)))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5174"))
                .andExpect(jsonPath("$.data.verificationRequired").value(false))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.user.branch").value("IT"))
                .andExpect(jsonPath("$.data.user.emailVerified").value(true))
                .andReturn();

        JsonNode foundationJson = objectMapper.readTree(foundationRes.getResponse().getContentAsString());
        String token = foundationJson.path("data").path("accessToken").asText();

        User foundationUser = userRepository.findByEmail("pranay.gupta.it27@jecrc.ac.in").orElseThrow();
        assertThat(foundationUser.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(foundationUser.getBranch()).isEqualTo(DepartmentBranch.IT);
        assertThat(foundationUser.isEmailVerified()).isTrue();
        assertThat(foundationUser.getEmailVerifiedAt()).isNotNull();
        assertThat(otpRepository.count()).isZero();

        // /auth/me & login expose branch right away
        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.branch").value("IT"));

        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail("pranay.gupta.it27@jecrc.ac.in");
        loginReq.setPassword("StudentPass@123");
        loginReq.setExpectedRole(UserRole.STUDENT);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.branch").value("IT"));

        // JECRC University is disabled in Phase 1
        RegisterRequest univReq = new RegisterRequest();
        univReq.setFullName("Ananya Jain");
        univReq.setEmail("ananya@jecrcu.edu.in");
        univReq.setPassword("StudentPass@123");
        univReq.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(univReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.email").exists());
    }

    @Test
    void institutionalValidationCompanyAndAdminAuth_remainIntactWhenOtpDisabled() throws Exception {
        for (String badEmail : new String[]{"student@gmail.com", "student.civil27@jecrc.ac.in"}) {
            RegisterRequest badReq = new RegisterRequest();
            badReq.setFullName("Invalid Candidate");
            badReq.setEmail(badEmail);
            badReq.setPassword("StudentPass@123");
            badReq.setRole(UserRole.STUDENT);

            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(badReq)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors.email").exists());
        }

        // Company registration unchanged
        RegisterRequest coReq = new RegisterRequest();
        coReq.setFullName("Acme HR");
        coReq.setEmail("hr@acme-prelaunch.com");
        coReq.setPassword("CompanyPass@123");
        coReq.setRole(UserRole.COMPANY);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(coReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // Admin login unchanged
        User admin = new User();
        admin.setFullName("Admin User");
        admin.setEmail("admin.prelaunch@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        admin.setEmailVerified(true);
        userRepository.save(admin);

        LoginRequest adminLogin = new LoginRequest();
        adminLogin.setEmail("admin.prelaunch@college.edu");
        adminLogin.setPassword("AdminPass@123");
        adminLogin.setExpectedPortal(com.placement.auth.dto.LoginPortal.ADMIN);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }
}
