package com.placement.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.support.CapturingTestMailSender;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.AdminCreateStudentRequest;
import com.placement.student.dto.PersonalInfoDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.StudentProfileResponse;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import com.placement.student.service.StudentService;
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

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class AuthModulePhase2IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private EmailVerificationOtpRepository emailVerificationOtpRepository;

    @Autowired
    private CapturingTestMailSender capturingTestMailSender;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private PlacementDriveRepository placementDriveRepository;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private InterviewRepository interviewRepository;

    @Autowired
    private OfferRepository offerRepository;

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationAnnouncementRepository notificationAnnouncementRepository;

    @Autowired
    private StudentService studentService;

    @BeforeEach
    void cleanDatabase() {
        notificationRepository.deleteAllInBatch();
        notificationAnnouncementRepository.deleteAllInBatch();
        attendanceRepository.deleteAllInBatch();
        offerRepository.deleteAllInBatch();
        interviewRepository.deleteAllInBatch();
        applicationRepository.deleteAllInBatch();
        resumeRepository.deleteAllInBatch();
        placementDriveRepository.deleteAllInBatch();
        companyRepository.deleteAllInBatch();
        studentRepository.deleteAllInBatch();
        refreshTokenRepository.deleteAllInBatch();
        emailVerificationOtpRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        capturingTestMailSender.clear();
    }

    @Test
    void jecrcFoundationStudentRegistration_persistsInstitutionAndIntegratesWithPortalsAndProfile() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Pranay Gupta");
        req.setEmail("Pranay.Gupta.IT27@JECRC.AC.IN");
        req.setPassword("StudentPass@123");
        req.setRole(UserRole.STUDENT);

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.verificationRequired").value(true))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(jsonPath("$.data.user.email").value("pranay.gupta.it27@jecrc.ac.in"))
                .andExpect(jsonPath("$.data.user.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.user.branch").value("IT"))
                .andReturn();

        JsonNode regNode = objectMapper.readTree(regResult.getResponse().getContentAsString());
        long userId = regNode.path("data").path("user").path("id").asLong();

        User persisted = userRepository.findById(userId).orElseThrow();
        assertThat(persisted.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(persisted.getBranch()).isEqualTo(DepartmentBranch.IT);
        assertThat(persisted.isEmailVerified()).isFalse();

        // Verify email with captured 6-digit OTP
        VerifyEmailRequest verifyReq = new VerifyEmailRequest();
        verifyReq.setEmail("pranay.gupta.it27@jecrc.ac.in");
        verifyReq.setOtp(capturingTestMailSender.getLatestOtpFor("pranay.gupta.it27@jecrc.ac.in"));
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true))
                .andExpect(jsonPath("$.data.branch").value("IT"));

        // Phase 1 portal login accepts STUDENT after OTP verification and rejects COMPANY mismatch
        LoginRequest loginStudent = new LoginRequest();
        loginStudent.setEmail("pranay.gupta.it27@jecrc.ac.in");
        loginStudent.setPassword("StudentPass@123");
        loginStudent.setExpectedRole(UserRole.STUDENT);
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginStudent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.user.branch").value("IT"))
                .andReturn();

        String token = objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        // /auth/me exposes institution and branch
        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.branch").value("IT"));

        LoginRequest wrongPortal = new LoginRequest();
        wrongPortal.setEmail("pranay.gupta.it27@jecrc.ac.in");
        wrongPortal.setPassword("StudentPass@123");
        wrongPortal.setExpectedRole(UserRole.COMPANY);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPortal)))
                .andExpect(status().isForbidden());

        // Student profile overrides spoofed collegeName and spoofed branch using authoritative User identity
        StudentProfileRequest profileReq = buildStudentProfileRequest("Attempted Spoofed College", "23EJBIT001");
        profileReq.getAcademicDetails().setBranch("CSE");
        StudentProfileResponse created = studentService.createOwnProfile(userId, profileReq);
        assertThat(created.getAcademicDetails().getCollegeName()).isEqualTo("JECRC Foundation");
        assertThat(created.getAcademicDetails().getBranch()).isEqualTo("IT");

        // Mark student VERIFIED then update non-academic bio while trying to spoof branch -> stays IT & VERIFIED
        Student entity = studentRepository.findByUserId(userId).orElseThrow();
        entity.setVerificationStatus(VerificationStatus.VERIFIED);
        studentRepository.save(entity);

        StudentProfileRequest updateReq = buildStudentProfileRequest("Spoof Attempt On Update", "23EJBIT001");
        updateReq.getAcademicDetails().setBranch("CSE");
        updateReq.getPersonalInfo().setBio("Updated student bio");
        StudentProfileResponse updated = studentService.updateOwnProfile(userId, updateReq);
        assertThat(updated.getAcademicDetails().getCollegeName()).isEqualTo("JECRC Foundation");
        assertThat(updated.getAcademicDetails().getBranch()).isEqualTo("IT");
        assertThat(updated.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    @Test
    void jecrcUniversityStudentRegistration_isRejectedWhenUniversityFlagDisabled() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Ananya Jain");
        req.setEmail("ananya_2027@jecrcu.edu.in");
        req.setPassword("StudentPass@123");
        req.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.email").exists());

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void invalidStudentRegistrations_return400WithoutCreatingUsers() throws Exception {
        String[] invalidEmails = {
                "student@gmail.com",
                "student@yahoo.com",
                "student.ai27@jecrc.ac.in",
                "student.civil27@jecrc.ac.in",
                "student.it@jecrc.ac.in",
                "student.it2027@jecrc.ac.in",
                "student@jecrc.ac.in"
        };

        for (String email : invalidEmails) {
            RegisterRequest req = new RegisterRequest();
            req.setFullName("Invalid Candidate");
            req.setEmail(email);
            req.setPassword("StudentPass@123");
            req.setRole(UserRole.STUDENT);

            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors.email").exists());
        }

        assertThat(userRepository.count()).isZero();

        // Verify .csaiYY and .aidsYY resolve independently to CSAI and AIDS
        for (String[] pair : new String[][]{
                {"a.b.c.csai27@jecrc.ac.in", "CSAI"},
                {"a.b.c.aids27@jecrc.ac.in", "AIDS"}
        }) {
            RegisterRequest validReq = new RegisterRequest();
            validReq.setFullName("Branch Student");
            validReq.setEmail(pair[0]);
            validReq.setPassword("StudentPass@123");
            validReq.setRole(UserRole.STUDENT);

            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(validReq)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.user.institution").value("JECRC_FOUNDATION"))
                    .andExpect(jsonPath("$.data.user.branch").value(pair[1]));
        }
    }

    @Test
    void companyRegistrationLegacyLoginAndAdminCreateStudentCompatibility_remainIntact() throws Exception {
        // Company uses personal/corporate domain freely
        RegisterRequest coReq = new RegisterRequest();
        coReq.setFullName("Recruiter HR");
        coReq.setEmail("hr.lead@gmail.com");
        coReq.setPassword("CompanyPass@123");
        coReq.setRole(UserRole.COMPANY);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(coReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.institution").doesNotExist());

        // Legacy student with @college.edu and null institution can still log in and receive admin-created collegeName
        User legacyStudent = new User();
        legacyStudent.setFullName("Legacy Student");
        legacyStudent.setEmail("legacy.student@college.edu");
        legacyStudent.setPassword(passwordEncoder.encode("StudentPass@123"));
        legacyStudent.setRole(UserRole.STUDENT);
        legacyStudent.setInstitution(null);
        legacyStudent.setEnabled(true);
        User savedLegacy = userRepository.save(legacyStudent);

        LoginRequest legacyLogin = new LoginRequest();
        legacyLogin.setEmail("legacy.student@college.edu");
        legacyLogin.setPassword("StudentPass@123");
        legacyLogin.setExpectedRole(UserRole.STUDENT);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(legacyLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("legacy.student@college.edu"));

        AdminCreateStudentRequest adminReq = new AdminCreateStudentRequest();
        adminReq.setUserId(savedLegacy.getId());
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("Legacy Partner Institute");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber("LEGACY001");
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.20"));
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);
        adminReq.setAcademicDetails(academic);

        User superAdmin = new User();
        superAdmin.setFullName("Phase 2 Super Admin");
        superAdmin.setEmail("superadmin.phase2@jecrc.ac.in");
        superAdmin.setPassword(passwordEncoder.encode("SuperPass@123"));
        superAdmin.setRole(UserRole.SUPER_ADMIN);
        superAdmin.setEnabled(true);
        User savedSuperAdmin = userRepository.save(superAdmin);

        StudentProfileResponse adminCreated = studentService.createProfileByAdmin(savedSuperAdmin.getId(), adminReq);
        assertThat(adminCreated.getAcademicDetails().getCollegeName()).isEqualTo("Legacy Partner Institute");
    }

    private StudentProfileRequest buildStudentProfileRequest(String collegeName, String enrollment) {
        PersonalInfoDto personal = new PersonalInfoDto();
        personal.setBio("Computer science undergraduate");

        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName(collegeName);
        academic.setCourse("B.Tech");
        academic.setBranch("IT");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.60"));
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);

        StudentProfileRequest req = new StudentProfileRequest();
        req.setPersonalInfo(personal);
        req.setAcademicDetails(academic);
        return req;
    }
}
