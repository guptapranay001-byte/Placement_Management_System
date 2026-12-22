package com.placement.resume;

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
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.repository.StudentRepository;
import com.placement.support.CapturingTestMailSender;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ResumeModuleIntegrationTest {

    @TempDir
    static Path tempResumeStorage;

    @DynamicPropertySource
    static void registerStorageDir(DynamicPropertyRegistry registry) {
        registry.add("app.resume.storage-dir", () -> tempResumeStorage.toAbsolutePath().toString());
        registry.add("app.resume.max-file-size-bytes", () -> "5242880");
    }

    private static final byte[] PDF_V1 = (
            "%PDF-1.4\n1 0 obj\n<< /Title (Resume V1) >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    private static final byte[] PDF_V2 = (
            "%PDF-1.5\n1 0 obj\n<< /Title (Resume V2 Updated) >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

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
    void resumeUploadReplaceDownloadVersionHistoryIsolationAndDelete_succeedsEndToEnd() throws Exception {
        // 1. Register two students and a company user, and seed an admin
        String studentAToken = registerAndExtractToken("Student A", "studenta.res.it27@jecrc.ac.in", UserRole.STUDENT);
        long studentAId = createStudentProfile(studentAToken, "23BCON801");

        String studentBToken = registerAndExtractToken("Student B", "studentb.res.cse27@jecrc.ac.in", UserRole.STUDENT);
        createStudentProfile(studentBToken, "23BCON802");

        String companyToken = registerAndExtractToken("Recruiter", "hr.res@company.com", UserRole.COMPANY);

        User admin = new User();
        admin.setFullName("Placement Admin");
        admin.setEmail("admin.res@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
        String adminToken = loginAndExtractToken("admin.res@college.edu", "AdminPass@123");

        // 2. Reject spoofed non-PDF file content before writing to filesystem
        MockMultipartFile spoofed = new MockMultipartFile(
                "file", "fake.pdf", MediaType.APPLICATION_PDF_VALUE, "not a pdf".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(spoofed)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isBadRequest());
        assertThat(countStoredPdfFiles()).isZero();

        // 3. Student A uploads v1
        MockMultipartFile v1File = new MockMultipartFile(
                "file", "student_a_v1.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_V1
        );
        MvcResult uploadRes = mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(v1File)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.versionNumber").value(1))
                .andExpect(jsonPath("$.data.active").value(true))
                .andReturn();
        long v1Id = objectMapper.readTree(uploadRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        assertThat(countStoredPdfFiles()).isEqualTo(1);

        // 4. Student A replaces with v2 via PUT /me
        MockMultipartFile v2File = new MockMultipartFile(
                "file", "student_a_v2.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_V2
        );
        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(v2File)
                        .with(req -> {
                            req.setMethod("PUT");
                            return req;
                        })
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber").value(2))
                .andExpect(jsonPath("$.data.active").value(true));
        assertThat(countStoredPdfFiles()).isEqualTo(2);

        // 5. Student A views version history & downloads both current (v2) and previous (v1)
        mockMvc.perform(get("/api/v1/resumes/me/versions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeVersionNumber").value(2))
                .andExpect(jsonPath("$.data.totalVersions").value(2));

        mockMvc.perform(get("/api/v1/resumes/me/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF_V2));

        mockMvc.perform(get("/api/v1/resumes/me/versions/{id}/download", v1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF_V1));

        // 6. Student B receives consistent 404 for Student A's resume version (same as nonexistent ID); Company is blocked; Unauthenticated is 401
        mockMvc.perform(get("/api/v1/resumes/me/versions/{id}/download", v1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/resumes/me/versions/{id}/download", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/resumes/students/{studentId}", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/resumes/students/{studentId}", studentAId))
                .andExpect(status().isUnauthorized());

        // 6b. Branch-scoped BRANCH_ADMIN access: IT admin can read/download IT student A; CSE admin gets 403; neither can delete
        User itBranchAdmin = new User();
        itBranchAdmin.setFullName("IT Branch Admin");
        itBranchAdmin.setEmail("tpo.it.res@jecrc.ac.in");
        itBranchAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        itBranchAdmin.setRole(UserRole.BRANCH_ADMIN);
        itBranchAdmin.setInstitution(Institution.JECRC_FOUNDATION);
        itBranchAdmin.setBranch(DepartmentBranch.IT);
        itBranchAdmin.setEnabled(true);
        userRepository.save(itBranchAdmin);

        User cseBranchAdmin = new User();
        cseBranchAdmin.setFullName("CSE Branch Admin");
        cseBranchAdmin.setEmail("tpo.cse.res@jecrc.ac.in");
        cseBranchAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        cseBranchAdmin.setRole(UserRole.BRANCH_ADMIN);
        cseBranchAdmin.setInstitution(Institution.JECRC_FOUNDATION);
        cseBranchAdmin.setBranch(DepartmentBranch.CSE);
        cseBranchAdmin.setEnabled(true);
        userRepository.save(cseBranchAdmin);

        String itAdminToken = loginAndExtractToken("tpo.it.res@jecrc.ac.in", "AdminPass@123");
        String cseAdminToken = loginAndExtractToken("tpo.cse.res@jecrc.ac.in", "AdminPass@123");

        mockMvc.perform(get("/api/v1/resumes/students/{studentId}", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.originalFilename").value("student_a_v2.pdf"));

        mockMvc.perform(get("/api/v1/resumes/students/{studentId}/versions", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVersions").value(2));

        mockMvc.perform(get("/api/v1/resumes/students/{studentId}/download", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF_V2));

        mockMvc.perform(get("/api/v1/resumes/students/{studentId}/versions/{versionId}/download", studentAId, v1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF_V1));

        // Cross-branch BRANCH_ADMIN (CSE) blocked from IT Student A on all 4 read/download endpoints
        mockMvc.perform(get("/api/v1/resumes/students/{studentId}", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/resumes/students/{studentId}/versions", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/resumes/students/{studentId}/download", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/resumes/students/{studentId}/versions/{versionId}/download", studentAId, v1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isForbidden());

        // Even same-branch BRANCH_ADMIN cannot delete student resumes
        mockMvc.perform(delete("/api/v1/resumes/students/{studentId}", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken))
                .andExpect(status().isForbidden());

        // 7. Super Admin views across branches, downloads v1, then deletes all resumes for Student A (files + DB rows cleaned)
        mockMvc.perform(get("/api/v1/resumes/students/{studentId}", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/resumes/students/{studentId}/versions", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVersions").value(2));

        mockMvc.perform(get("/api/v1/resumes/students/{studentId}/versions/{versionId}/download", studentAId, v1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF_V1));

        mockMvc.perform(delete("/api/v1/resumes/students/{studentId}", studentAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertThat(countStoredPdfFiles()).isZero();
        mockMvc.perform(get("/api/v1/resumes/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isNotFound());
    }

    private long countStoredPdfFiles() throws Exception {
        try (var stream = Files.walk(tempResumeStorage)) {
            return stream.filter(Files::isRegularFile).count();
        }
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

    private long createStudentProfile(String studentToken, String enrollment) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC University");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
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
