package com.placement.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.ApplicationStatus;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.support.CapturingTestMailSender;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.placement.dto.DriveStatusUpdateRequest;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.StudentVerificationRequest;
import com.placement.student.dto.UpdateSkillsRequest;
import com.placement.student.entity.VerificationStatus;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApplicationModuleIntegrationTest {

    @TempDir
    static Path tempResumeStorage;

    @DynamicPropertySource
    static void registerStorageDir(DynamicPropertyRegistry registry) {
        registry.add("app.resume.storage-dir", () -> tempResumeStorage.toAbsolutePath().toString());
    }

    private static final byte[] SAMPLE_PDF = (
            "%PDF-1.4\n1 0 obj\n<< /Title (Candidate Resume) >>\nendobj\n%%EOF\n"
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

    @Test
    void fullApplicationLifecycle_enforcesEligibilityResumesIsolationTransitionsAndFilters() throws Exception {
        // 1. Seed Admin
        User admin = new User();
        admin.setFullName("Placement Officer");
        admin.setEmail("tpo.phase6@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
        String adminToken = loginAndExtractToken("tpo.phase6@college.edu", "AdminPass@123");

        // 2. Register and verify two companies
        String acmeToken = registerAndExtractToken("Acme HR", "hr@acme.p6.com", UserRole.COMPANY);
        long acmeId = createAndVerifyCompany(adminToken, acmeToken, "Acme Phase6");

        String betaToken = registerAndExtractToken("Beta HR", "hr@beta.p6.com", UserRole.COMPANY);
        long betaId = createAndVerifyCompany(adminToken, betaToken, "Beta Phase6");

        // 3. Register three students: A (verified + resume), B (unverified/low CGPA), C (verified, no resume)
        String studentAToken = registerAndExtractToken("Ananya Sharma", "ananya.p6.cse27@jecrc.ac.in", UserRole.STUDENT);
        long studentAId = createStudentProfile(studentAToken, "23BCON951", new BigDecimal("8.90"));
        verifyStudentWithSkills(adminToken, studentAToken, studentAId, List.of("Java", "Spring Boot"));
        uploadResume(studentAToken, "Ananya_Resume.pdf");

        String studentBToken = registerAndExtractToken("Rohan Das", "rohan.p6.it27@jecrc.ac.in", UserRole.STUDENT);
        createStudentProfile(studentBToken, "23BCON952", new BigDecimal("6.10"));

        String studentCToken = registerAndExtractToken("Kavya Nair", "kavya.p6.aids27@jecrc.ac.in", UserRole.STUDENT);
        long studentCId = createStudentProfile(studentCToken, "23BCON953", new BigDecimal("8.40"));
        verifyStudentWithSkills(adminToken, studentCToken, studentCId, List.of("Java", "Spring Boot"));

        // 4. Create drives: open Acme drive, closed Acme drive, future Acme drive, open Beta drive
        LocalDateTime now = LocalDateTime.now();
        long acmeOpenDriveId = createDrive(adminToken, acmeId, "Java Developer", DriveStatus.OPEN,
                now.minusHours(2), now.plusDays(5));
        long acmeClosedDriveId = createDrive(adminToken, acmeId, "Closed Role", DriveStatus.DRAFT,
                now.minusHours(2), now.plusDays(5));
        closeDrive(adminToken, acmeClosedDriveId);
        long acmeFutureDriveId = createDrive(adminToken, acmeId, "Future Role", DriveStatus.OPEN,
                now.plusDays(2), now.plusDays(10));
        long betaOpenDriveId = createDrive(adminToken, betaId, "Beta Backend", DriveStatus.OPEN,
                now.minusHours(2), now.plusDays(5));

        // 5. Reject ineligible student, closed drive, and future drive
        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload(acmeOpenDriveId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload(acmeClosedDriveId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload(acmeFutureDriveId)))
                .andExpect(status().isBadRequest());

        // 6. Student A applies cleanly to Acme Open Drive (active resume auto-attached) and Beta Open Drive
        MvcResult appARes = mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload(acmeOpenDriveId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("APPLIED"))
                .andExpect(jsonPath("$.data.resumeAvailable").value(true))
                .andExpect(jsonPath("$.data.resumeOriginalFilename").value("Ananya_Resume.pdf"))
                .andExpect(jsonPath("$.data.storageFilename").doesNotExist())
                .andExpect(jsonPath("$.data.storageKey").doesNotExist())
                .andReturn();
        long appAId = extractId(appARes);

        // Duplicate apply fails with 409 Conflict
        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload(acmeOpenDriveId)))
                .andExpect(status().isConflict());

        MvcResult appBetaRes = mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload(betaOpenDriveId)))
                .andExpect(status().isCreated())
                .andReturn();
        long appBetaId = extractId(appBetaRes);

        // Student C applies without active resume (optional default -> resumeAvailable=false)
        MvcResult appCRes = mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentCToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload(acmeOpenDriveId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.resumeAvailable").value(false))
                .andReturn();
        long appCId = extractId(appCRes);

        // 7. Student ownership isolation
        mockMvc.perform(get("/api/v1/applications/{id}", appCId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/applications/{id}/withdraw", appCId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isForbidden());

        // 8. Company access & cross-company isolation
        mockMvc.perform(get("/api/v1/applications/company")
                        .param("search", "ananya")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(appAId));

        mockMvc.perform(get("/api/v1/applications/company/drives/{driveId}", betaOpenDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken))
                .andExpect(status().isForbidden());

        UpdateApplicationStatusRequest reviewReq = new UpdateApplicationStatusRequest();
        reviewReq.setStatus(ApplicationStatus.UNDER_REVIEW);
        reviewReq.setRemarks("Shortlisted by tech panel");

        mockMvc.perform(patch("/api/v1/applications/company/{id}/status", appBetaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reviewReq)))
                .andExpect(status().isForbidden());

        // 9. Valid and invalid status progressions
        UpdateApplicationStatusRequest skipReq = new UpdateApplicationStatusRequest();
        skipReq.setStatus(ApplicationStatus.SELECTED);
        mockMvc.perform(patch("/api/v1/applications/company/{id}/status", appAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skipReq)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/v1/applications/company/{id}/status", appAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reviewReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.data.remarks").value("Shortlisted by tech panel"));

        // Student view masks internal recruiter remarks
        mockMvc.perform(get("/api/v1/applications/{id}", appAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.remarks").doesNotExist());

        // Advance to SHORTLISTED then SELECTED
        UpdateApplicationStatusRequest shortlistReq = new UpdateApplicationStatusRequest();
        shortlistReq.setStatus(ApplicationStatus.SHORTLISTED);
        mockMvc.perform(patch("/api/v1/applications/company/{id}/status", appAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shortlistReq)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", appAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skipReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SELECTED"));

        // Student C withdraws and cannot be reopened or reapplied
        mockMvc.perform(patch("/api/v1/applications/{id}/withdraw", appCId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentCToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.data.withdrawnAt").isNotEmpty());

        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", appCId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reviewReq)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentCToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applyPayload(acmeOpenDriveId)))
                .andExpect(status().isConflict());

        // 10. Admin overview & drive applicants endpoints
        mockMvc.perform(get("/api/v1/applications/admin")
                        .param("companyId", String.valueOf(acmeId))
                        .param("status", "SELECTED")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(get("/api/v1/applications/admin/drives/{driveId}", acmeOpenDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    private String applyPayload(long driveId) throws Exception {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(driveId);
        return objectMapper.writeValueAsString(req);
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

    private long createStudentProfile(String studentToken, String enrollment, BigDecimal cgpa) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(cgpa);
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
        return extractId(res);
    }

    private void verifyStudentWithSkills(String adminToken, String studentToken, long studentId, List<String> skills) throws Exception {
        UpdateSkillsRequest skillsReq = new UpdateSkillsRequest();
        skillsReq.setSkills(skills);
        mockMvc.perform(patch("/api/v1/students/me/skills")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skillsReq)))
                .andExpect(status().isOk());

        StudentVerificationRequest verify = new StudentVerificationRequest();
        verify.setVerificationStatus(VerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/students/{id}/verification", studentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify)))
                .andExpect(status().isOk());
    }

    private void uploadResume(String studentToken, String filename) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", filename, MediaType.APPLICATION_PDF_VALUE, SAMPLE_PDF);
        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isCreated());
    }

    private long createDrive(
            String adminToken,
            long companyId,
            String title,
            DriveStatus status,
            LocalDateTime opening,
            LocalDateTime closing
    ) throws Exception {
        PlacementDriveRequest req = new PlacementDriveRequest();
        req.setCompanyId(companyId);
        req.setJobTitle(title);
        req.setJobDescription("Develop and maintain backend APIs.");
        req.setJobLocation("Bengaluru");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("14.00"));
        req.setMinCgpa(new BigDecimal("7.50"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(List.of("CSE", "IT", "AIDS"));
        req.setEligibleGraduationYears(List.of(2027));
        req.setRequiredSkills(List.of("Java"));
        req.setVacancies(5);
        req.setApplicationOpeningDate(opening);
        req.setApplicationClosingDate(closing);
        req.setStatus(status);

        MvcResult res = mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return extractId(res);
    }

    private void closeDrive(String adminToken, long driveId) throws Exception {
        DriveStatusUpdateRequest req = new DriveStatusUpdateRequest();
        req.setStatus(DriveStatus.CLOSED);
        mockMvc.perform(patch("/api/v1/drives/{driveId}/status", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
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
