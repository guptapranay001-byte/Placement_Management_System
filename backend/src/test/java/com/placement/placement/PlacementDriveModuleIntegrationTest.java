package com.placement.placement;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.dto.LoginPortal;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.support.CapturingTestMailSender;
import com.placement.company.dto.CompanyAccountStatusRequest;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.placement.dto.DriveStatusUpdateRequest;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.PlacementDriveClosureScheduler;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.StudentVerificationRequest;
import com.placement.student.dto.UpdateSkillsRequest;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlacementDriveModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private PlacementDriveRepository driveRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private PlacementDriveClosureScheduler driveClosureScheduler;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CapturingTestMailSender capturingTestMailSender;

    @Test
    void placementDriveLifecycle_enforcesVerifiedCompanyOpenWindowAndStudentEligibilityEndToEnd() throws Exception {
        // 1. Seed Admin and login
        User admin = new User();
        admin.setFullName("TPO Officer");
        admin.setEmail("tpo.phase4@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
        String adminToken = loginAndExtractToken("tpo.phase4@college.edu", "AdminPass@123");

        // 2. Register Company and create profile (starts PENDING)
        String companyToken = registerAndExtractToken("TechCorp HR", "hr@techcorp.io", "CompanyPass@123", UserRole.COMPANY);
        long companyId = createCompanyProfile(companyToken);

        // 3. Admin cannot create drive for unverified company
        PlacementDriveRequest driveRequest = buildDriveRequest(companyId);
        mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(driveRequest)))
                .andExpect(status().isBadRequest());

        // 4. Admin verifies company, then creates DRAFT drive and opens it
        CompanyVerificationRequest verifyCompany = new CompanyVerificationRequest();
        verifyCompany.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        verifyCompany.setVerificationRemarks("Company verified for campus hiring");
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyCompany)))
                .andExpect(status().isOk());

        MvcResult driveCreateRes = mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(driveRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        long driveId = objectMapper.readTree(driveCreateRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 5. Register student, create profile (without Spring Boot skill yet), verify student
        String studentToken = registerAndExtractToken("Riya Gupta", "riya.phase4.cse27@jecrc.ac.in", "StudentPass@123", UserRole.STUDENT);
        long studentId = createStudentProfile(studentToken);

        // Student cannot see DRAFT drive in /open
        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // Open drive
        DriveStatusUpdateRequest openReq = new DriveStatusUpdateRequest();
        openReq.setStatus(DriveStatus.OPEN);
        mockMvc.perform(patch("/api/v1/drives/{id}/status", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(openReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applicationWindowOpen").value(true));

        // Student now sees open drive
        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].jobTitle").value("Platform Engineer"));

        // Eligibility fails initially (unverified + missing skill)
        mockMvc.perform(get("/api/v1/drives/{id}/eligibility", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(false))
                .andExpect(jsonPath("$.data.verificationPassed").value(false))
                .andExpect(jsonPath("$.data.skillsPassed").value(false));

        // Admin verifies student and student adds required skill
        StudentVerificationRequest verifyStudent = new StudentVerificationRequest();
        verifyStudent.setVerificationStatus(VerificationStatus.VERIFIED);
        verifyStudent.setVerificationRemarks("Transcripts verified");
        mockMvc.perform(patch("/api/v1/students/{id}/verification", studentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyStudent)))
                .andExpect(status().isOk());

        UpdateSkillsRequest skillsReq = new UpdateSkillsRequest();
        skillsReq.setSkills(List.of("Java", "Spring Boot"));
        mockMvc.perform(patch("/api/v1/students/me/skills")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skillsReq)))
                .andExpect(status().isOk());

        // Eligibility now passes!
        mockMvc.perform(get("/api/v1/drives/{id}/eligibility", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.reasons").isEmpty());

        // Admin closes drive -> removed from /open and eligibility becomes false
        DriveStatusUpdateRequest closeReq = new DriveStatusUpdateRequest();
        closeReq.setStatus(DriveStatus.CLOSED);
        mockMvc.perform(patch("/api/v1/drives/{id}/status", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(closeReq)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(get("/api/v1/drives/{id}/eligibility", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(false))
                .andExpect(jsonPath("$.data.applicationWindowOpen").value(false));
    }

    private String registerAndExtractToken(String fullName, String email, String password, UserRole role) throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName(fullName);
        req.setEmail(email);
        req.setPassword(password);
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
            return loginAndExtractToken(email, password);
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

    private long createCompanyProfile(String companyToken) throws Exception {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("Sonia Rao");
        recruiter.setDesignation("Talent Lead");
        recruiter.setEmail("sonia@techcorp.io");

        CompanyProfileRequest req = new CompanyProfileRequest();
        req.setCompanyName("TechCorp Global");
        req.setIndustry("Software");
        req.setWebsite("https://techcorp.io");
        req.setLocation("Bengaluru");
        req.setCompanySize(CompanySize.LARGE_1001_5000);
        req.setContactEmail("campus@techcorp.io");
        req.setRecruiterInfo(recruiter);

        MvcResult res = mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createStudentProfile(String studentToken) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC University");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber("23BCON999");
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.90"));
        academic.setActiveBacklogs(0);

        StudentProfileRequest req = new StudentProfileRequest();
        req.setAcademicDetails(academic);
        req.setSkills(List.of("Java"));

        MvcResult res = mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private PlacementDriveRequest buildDriveRequest(long companyId) {
        PlacementDriveRequest req = new PlacementDriveRequest();
        req.setCompanyId(companyId);
        req.setJobTitle("Platform Engineer");
        req.setJobDescription("Develop cloud-native placement platform microservices.");
        req.setJobLocation("Bengaluru, India");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("15.00"));
        req.setSalaryDetails("13 LPA Base + 2 LPA Joining Bonus");
        req.setMinCgpa(new BigDecimal("7.50"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(List.of("CSE", "IT"));
        req.setEligibleGraduationYears(List.of(2027));
        req.setRequiredSkills(List.of("Java", "Spring Boot"));
        req.setVacancies(8);
        req.setApplicationOpeningDate(LocalDateTime.now().minusHours(1));
        req.setApplicationClosingDate(LocalDateTime.now().plusDays(14));
        req.setSelectionProcess("Coding Test -> Tech Round 1 -> Tech Round 2 -> HR");
        return req;
    }

    @Test
    void phase5b1_enforcesEightBranchValidationAndDisabledCompanyRejection() throws Exception {
        User admin = new User();
        admin.setFullName("Super Admin");
        admin.setEmail("super.p5b1@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
        String adminToken = loginAndExtractToken(admin.getEmail(), "AdminPass@123");

        String companyToken = registerAndExtractToken("Cloud Corp HR", "hr.p5b1@cloudcorp.io", "CompanyPass@123", UserRole.COMPANY);
        long companyId = createCompanyProfile(companyToken);

        CompanyVerificationRequest verifyCompany = new CompanyVerificationRequest();
        verifyCompany.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        verifyCompany.setVerificationRemarks("Verified");
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyCompany)))
                .andExpect(status().isOk());

        // Reject AI branch
        PlacementDriveRequest aiReq = buildDriveRequest(companyId);
        aiReq.setEligibleBranches(List.of("AI"));
        mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(aiReq)))
                .andExpect(status().isBadRequest());

        // Accept all 8 official branches
        PlacementDriveRequest allEightReq = buildDriveRequest(companyId);
        allEightReq.setEligibleBranches(List.of("CSE", "IT", "CSAI", "ME", "CE", "EE", "AIDS", "ECE"));
        MvcResult createdRes = mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(allEightReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.eligibleBranches.length()").value(8))
                .andReturn();
        long draftDriveId = objectMapper.readTree(createdRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // Disable verified company account -> cannot create new drive or open draft drive
        CompanyAccountStatusRequest disableReq = new CompanyAccountStatusRequest();
        disableReq.setEnabled(false);
        mockMvc.perform(patch("/api/v1/companies/{id}/account-status", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disableReq)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildDriveRequest(companyId))))
                .andExpect(status().isBadRequest());

        DriveStatusUpdateRequest openReq = new DriveStatusUpdateRequest();
        openReq.setStatus(DriveStatus.OPEN);
        mockMvc.perform(patch("/api/v1/drives/{id}/status", draftDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(openReq)))
                .andExpect(status().isBadRequest());

        // Re-enable verified company -> opening draft drive succeeds
        CompanyAccountStatusRequest enableReq = new CompanyAccountStatusRequest();
        enableReq.setEnabled(true);
        mockMvc.perform(patch("/api/v1/companies/{id}/account-status", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(enableReq)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/drives/{id}/status", draftDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(openReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"));
    }

    @Test
    void phase5b3_branchAdminReadOnlyDriveIsolation_andCseVsCsaiIndependence() throws Exception {
        User superAdmin = new User();
        superAdmin.setFullName("Super Admin");
        superAdmin.setEmail("super.p5b3@college.edu");
        superAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        superAdmin.setRole(UserRole.SUPER_ADMIN);
        superAdmin.setEnabled(true);
        userRepository.save(superAdmin);

        User cseAdmin = new User();
        cseAdmin.setFullName("CSE Branch Admin");
        cseAdmin.setEmail("admin.cse.p5b3@jecrc.ac.in");
        cseAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        cseAdmin.setRole(UserRole.BRANCH_ADMIN);
        cseAdmin.setInstitution(Institution.JECRC_FOUNDATION);
        cseAdmin.setBranch(DepartmentBranch.CSE);
        cseAdmin.setEnabled(true);
        userRepository.save(cseAdmin);

        User csaiAdmin = new User();
        csaiAdmin.setFullName("CSAI Branch Admin");
        csaiAdmin.setEmail("admin.csai.p5b3@jecrc.ac.in");
        csaiAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        csaiAdmin.setRole(UserRole.BRANCH_ADMIN);
        csaiAdmin.setInstitution(Institution.JECRC_FOUNDATION);
        csaiAdmin.setBranch(DepartmentBranch.CSAI);
        csaiAdmin.setEnabled(true);
        userRepository.save(csaiAdmin);

        String superToken = loginAdmin(superAdmin.getEmail(), "AdminPass@123");
        String cseAdminToken = loginAdmin(cseAdmin.getEmail(), "AdminPass@123");
        String csaiAdminToken = loginAdmin(csaiAdmin.getEmail(), "AdminPass@123");

        String companyToken = registerAndExtractToken("Apex HR", "hr.p5b3@apex.io", "CompanyPass@123", UserRole.COMPANY);
        long companyId = createCompanyProfile(companyToken);
        CompanyVerificationRequest verifyCompany = new CompanyVerificationRequest();
        verifyCompany.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        verifyCompany.setVerificationRemarks("Verified");
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyCompany)))
                .andExpect(status().isOk());

        PlacementDriveRequest cseReq = buildDriveRequest(companyId);
        cseReq.setJobTitle("CSE Backend Role");
        cseReq.setEligibleBranches(List.of("CSE", "IT"));
        long cseDriveId = createDriveAndReturnId(superToken, cseReq);

        PlacementDriveRequest csaiReq = buildDriveRequest(companyId);
        csaiReq.setJobTitle("CSAI ML Role");
        csaiReq.setEligibleBranches(List.of("CSAI"));
        long csaiDriveId = createDriveAndReturnId(superToken, csaiReq);

        // Unauthenticated gets 401
        mockMvc.perform(get("/api/v1/drives")).andExpect(status().isUnauthorized());

        // SUPER_ADMIN sees both drives across branches
        mockMvc.perform(get("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // CSE BRANCH_ADMIN sees only CSE drive, never CSAI drive
        mockMvc.perform(get("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(cseDriveId));

        mockMvc.perform(get("/api/v1/drives")
                        .param("branch", "CSAI")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/drives/{id}", cseDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobTitle").value("CSE Backend Role"));

        mockMvc.perform(get("/api/v1/drives/{id}", csaiDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isForbidden());

        // CSAI BRANCH_ADMIN sees only CSAI drive, never CSE drive
        mockMvc.perform(get("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(csaiDriveId));

        mockMvc.perform(get("/api/v1/drives/{id}", cseDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiAdminToken))
                .andExpect(status().isForbidden());

        // BRANCH_ADMIN cannot POST, PUT, PATCH /status, or DELETE
        mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cseReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/drives/{id}", cseDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cseReq)))
                .andExpect(status().isForbidden());

        DriveStatusUpdateRequest statusReq = new DriveStatusUpdateRequest();
        statusReq.setStatus(DriveStatus.OPEN);
        mockMvc.perform(patch("/api/v1/drives/{id}/status", cseDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/drives/{id}", cseDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseAdminToken))
                .andExpect(status().isForbidden());

        // SUPER_ADMIN retains full write/CRUD access
        mockMvc.perform(patch("/api/v1/drives/{id}/status", cseDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"));

        mockMvc.perform(delete("/api/v1/drives/{id}", csaiDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk());
    }

    private long createDriveAndReturnId(String token, PlacementDriveRequest req) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private String loginAdmin(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        req.setExpectedPortal(LoginPortal.ADMIN);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    @Test
    void phase5b4_studentOpenDrives_enforcesAuthoritativeBranchIsolationAcrossAllCases() throws Exception {
        User superAdmin = new User();
        superAdmin.setFullName("Super Admin");
        superAdmin.setEmail("super.p5b4@college.edu");
        superAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        superAdmin.setRole(UserRole.SUPER_ADMIN);
        superAdmin.setEnabled(true);
        userRepository.save(superAdmin);

        User itBranchAdmin = new User();
        itBranchAdmin.setFullName("IT Branch Admin");
        itBranchAdmin.setEmail("admin.it.p5b4@jecrc.ac.in");
        itBranchAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        itBranchAdmin.setRole(UserRole.BRANCH_ADMIN);
        itBranchAdmin.setInstitution(Institution.JECRC_FOUNDATION);
        itBranchAdmin.setBranch(DepartmentBranch.IT);
        itBranchAdmin.setEnabled(true);
        userRepository.save(itBranchAdmin);

        String superToken = loginAdmin(superAdmin.getEmail(), "AdminPass@123");
        String branchToken = loginAdmin(itBranchAdmin.getEmail(), "AdminPass@123");
        String companyToken = registerAndExtractToken("Nimbus HR", "hr.p5b4@nimbus.io", "CompanyPass@123", UserRole.COMPANY);
        long companyId = createCompanyProfile(companyToken);

        CompanyVerificationRequest verifyCompany = new CompanyVerificationRequest();
        verifyCompany.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        verifyCompany.setVerificationRemarks("Verified");
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyCompany)))
                .andExpect(status().isOk());

        // Create & open drives for IT-only, CSE-only, CSAI-only, and Shared [CSE, IT]
        PlacementDriveRequest itOnlyReq = buildDriveRequest(companyId);
        itOnlyReq.setJobTitle("A IT Only Role");
        itOnlyReq.setEligibleBranches(List.of("IT"));
        itOnlyReq.setStatus(DriveStatus.OPEN);
        createDriveAndReturnId(superToken, itOnlyReq);

        PlacementDriveRequest cseOnlyReq = buildDriveRequest(companyId);
        cseOnlyReq.setJobTitle("B CSE Only Role");
        cseOnlyReq.setEligibleBranches(List.of("CSE"));
        cseOnlyReq.setStatus(DriveStatus.OPEN);
        createDriveAndReturnId(superToken, cseOnlyReq);

        PlacementDriveRequest csaiOnlyReq = buildDriveRequest(companyId);
        csaiOnlyReq.setJobTitle("C CSAI Only Role");
        csaiOnlyReq.setEligibleBranches(List.of("CSAI"));
        csaiOnlyReq.setStatus(DriveStatus.OPEN);
        createDriveAndReturnId(superToken, csaiOnlyReq);

        PlacementDriveRequest sharedReq = buildDriveRequest(companyId);
        sharedReq.setJobTitle("D Shared CSE and IT Role");
        sharedReq.setEligibleBranches(List.of("CSE", "IT"));
        sharedReq.setStatus(DriveStatus.OPEN);
        createDriveAndReturnId(superToken, sharedReq);

        // 1. Register IT, CSE, CSAI students + unprofiled STUDENT
        String itStudentToken = registerAndExtractToken("IT Student", "it.p5b4.it27@jecrc.ac.in", "StudentPass@123", UserRole.STUDENT);
        createStudentProfileForEnrollment(itStudentToken, "23BCON501");

        String cseStudentToken = registerAndExtractToken("CSE Student", "cse.p5b4.cse27@jecrc.ac.in", "StudentPass@123", UserRole.STUDENT);
        createStudentProfileForEnrollment(cseStudentToken, "23BCON502");

        String csaiStudentToken = registerAndExtractToken("CSAI Student", "csai.p5b4.csai27@jecrc.ac.in", "StudentPass@123", UserRole.STUDENT);
        createStudentProfileForEnrollment(csaiStudentToken, "23BCON503");

        String unprofiledStudentToken = registerAndExtractToken("No Profile", "noprofile.p5b4.it27@jecrc.ac.in", "StudentPass@123", UserRole.STUDENT);

        // Legacy student with missing/invalid branch (bypassing policy via direct repo save)
        User invalidBranchUser = new User();
        invalidBranchUser.setFullName("Legacy Invalid Branch");
        invalidBranchUser.setEmail("legacy.p5b4@college.edu");
        invalidBranchUser.setPassword(passwordEncoder.encode("StudentPass@123"));
        invalidBranchUser.setRole(UserRole.STUDENT);
        invalidBranchUser.setBranch(null);
        invalidBranchUser.setEnabled(true);
        invalidBranchUser.setEmailVerified(true);
        userRepository.save(invalidBranchUser);
        Student invalidBranchStudent = new Student();
        invalidBranchStudent.setUser(invalidBranchUser);
        invalidBranchStudent.setCollegeName("Legacy College");
        invalidBranchStudent.setCourse("B.Tech");
        invalidBranchStudent.setBranch("AI");
        invalidBranchStudent.setEnrollmentNumber("23BCON599");
        invalidBranchStudent.setCurrentSemester(7);
        invalidBranchStudent.setGraduationYear(2027);
        invalidBranchStudent.setCgpa(new BigDecimal("8.00"));
        invalidBranchStudent.setActiveBacklogs(0);
        studentRepository.save(invalidBranchStudent);
        String invalidBranchToken = loginAndExtractToken("legacy.p5b4@college.edu", "StudentPass@123");

        // IT student sees IT-only + Shared [CSE, IT], sorted & paginated
        mockMvc.perform(get("/api/v1/drives/open")
                        .param("page", "0")
                        .param("size", "1")
                        .param("sort", "jobTitle,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].jobTitle").value("A IT Only Role"));

        mockMvc.perform(get("/api/v1/drives/open")
                        .param("page", "1")
                        .param("size", "1")
                        .param("sort", "jobTitle,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].jobTitle").value("D Shared CSE and IT Role"));

        // Client-supplied conflicting or invalid branch parameter cannot expose other branches (403)
        for (String spoofedBranch : List.of("CSE", "CSAI", "AI")) {
            mockMvc.perform(get("/api/v1/drives/open")
                            .param("branch", spoofedBranch)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + itStudentToken))
                    .andExpect(status().isForbidden());
        }

        // CSE student sees CSE-only + Shared [CSE, IT], NOT CSAI-only or IT-only
        mockMvc.perform(get("/api/v1/drives/open")
                        .param("sort", "jobTitle,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].jobTitle").value("B CSE Only Role"))
                .andExpect(jsonPath("$.data.content[1].jobTitle").value("D Shared CSE and IT Role"));

        // CSAI student sees only CSAI-only, NOT CSE-only or Shared [CSE, IT]
        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].jobTitle").value("C CSAI Only Role"));

        // Unprofiled student (404) and missing/invalid branch student (403) fail closed
        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + unprofiledStudentToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + invalidBranchToken))
                .andExpect(status().isForbidden());

        // Non-student roles keep existing 403 behavior on /drives/open
        mockMvc.perform(get("/api/v1/drives/open").header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/drives/open").header(HttpHeaders.AUTHORIZATION, "Bearer " + branchToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/drives/open").header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isForbidden());
    }

    private long createStudentProfileForEnrollment(String studentToken, String enrollment) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC Foundation");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.90"));
        academic.setActiveBacklogs(0);

        StudentProfileRequest req = new StudentProfileRequest();
        req.setAcademicDetails(academic);
        req.setSkills(List.of("Java", "Spring Boot"));

        MvcResult res = mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    @Test
    void phase5b5_directOpenDriveEligibilityAndAutomaticClosure_workEndToEnd() throws Exception {
        User superAdmin = new User();
        superAdmin.setFullName("Super Admin");
        superAdmin.setEmail("super.p5b5@college.edu");
        superAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        superAdmin.setRole(UserRole.SUPER_ADMIN);
        superAdmin.setEnabled(true);
        userRepository.save(superAdmin);

        String superToken = loginAdmin(superAdmin.getEmail(), "AdminPass@123");

        // Verified enabled company
        String coToken = registerAndExtractToken("Orbit HR", "hr.p5b5@orbit.io", "CompanyPass@123", UserRole.COMPANY);
        long coId = createCompanyProfile(coToken);
        CompanyVerificationRequest verifyCo = new CompanyVerificationRequest();
        verifyCo.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        verifyCo.setVerificationRemarks("Verified");
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", coId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyCo)))
                .andExpect(status().isOk());

        // Verified later-disabled company
        String disCoToken = registerAndExtractToken("Dormant HR", "hr.p5b5@dormant.io", "CompanyPass@123", UserRole.COMPANY);
        CompanyProfileRequest disReq = new CompanyProfileRequest();
        disReq.setCompanyName("Dormant Labs");
        disReq.setIndustry("Software");
        disReq.setWebsite("https://dormant.io");
        disReq.setLocation("Pune");
        disReq.setCompanySize(CompanySize.SMALL_51_200);
        disReq.setContactEmail("hr@dormant.io");
        RecruiterInfoDto rec = new RecruiterInfoDto();
        rec.setName("Dev");
        rec.setEmail("dev@dormant.io");
        disReq.setRecruiterInfo(rec);
        MvcResult disCoRes = mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + disCoToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disReq)))
                .andExpect(status().isCreated())
                .andReturn();
        long disCoId = objectMapper.readTree(disCoRes.getResponse().getContentAsString()).path("data").path("id").asLong();
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", disCoId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyCo)))
                .andExpect(status().isOk());

        // Drives: open CSE drive, open CSAI drive, draft CSE drive, closed CSE drive, and open drive from soon-to-be-disabled company
        PlacementDriveRequest openCseReq = buildDriveRequest(coId);
        openCseReq.setJobTitle("Direct CSE Platform Role");
        openCseReq.setEligibleBranches(List.of("CSE"));
        openCseReq.setStatus(DriveStatus.OPEN);
        long openCseId = createDriveAndReturnId(superToken, openCseReq);

        PlacementDriveRequest openCsaiReq = buildDriveRequest(coId);
        openCsaiReq.setJobTitle("Direct CSAI AI Role");
        openCsaiReq.setEligibleBranches(List.of("CSAI"));
        openCsaiReq.setStatus(DriveStatus.OPEN);
        long openCsaiId = createDriveAndReturnId(superToken, openCsaiReq);

        PlacementDriveRequest draftCseReq = buildDriveRequest(coId);
        draftCseReq.setJobTitle("Draft CSE Role");
        draftCseReq.setEligibleBranches(List.of("CSE"));
        long draftCseId = createDriveAndReturnId(superToken, draftCseReq);

        PlacementDriveRequest disabledCoDriveReq = buildDriveRequest(disCoId);
        disabledCoDriveReq.setJobTitle("Disabled Company Role");
        disabledCoDriveReq.setEligibleBranches(List.of("CSE"));
        disabledCoDriveReq.setStatus(DriveStatus.OPEN);
        long disabledCoDriveId = createDriveAndReturnId(superToken, disabledCoDriveReq);

        CompanyAccountStatusRequest disableCo = new CompanyAccountStatusRequest();
        disableCo.setEnabled(false);
        mockMvc.perform(patch("/api/v1/companies/{id}/account-status", disCoId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disableCo)))
                .andExpect(status().isOk());

        // Students: verified CSE + unprofiled CSE
        String cseToken = registerAndExtractToken("Karan CSE", "karan.p5b5.cse27@jecrc.ac.in", "StudentPass@123", UserRole.STUDENT);
        long cseStudentId = createStudentProfileForEnrollment(cseToken, "23BCON701");
        StudentVerificationRequest verifyStudent = new StudentVerificationRequest();
        verifyStudent.setVerificationStatus(VerificationStatus.VERIFIED);
        verifyStudent.setVerificationRemarks("Verified");
        mockMvc.perform(patch("/api/v1/students/{id}/verification", cseStudentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyStudent)))
                .andExpect(status().isOk());

        String unprofiledToken = registerAndExtractToken("No Profile", "noprof.p5b5.cse27@jecrc.ac.in", "StudentPass@123", UserRole.STUDENT);

        // 1. Direct open drive access security checks
        mockMvc.perform(get("/api/v1/drives/open/{id}", openCseId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/drives/open/{id}", openCseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/drives/open/{id}", openCseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + unprofiledToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/drives/open/999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isNotFound());

        // Full response on matching branch
        mockMvc.perform(get("/api/v1/drives/open/{id}", openCseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(openCseId))
                .andExpect(jsonPath("$.data.jobTitle").value("Direct CSE Platform Role"))
                .andExpect(jsonPath("$.data.jobDescription").isNotEmpty())
                .andExpect(jsonPath("$.data.selectionProcess").isNotEmpty())
                .andExpect(jsonPath("$.data.applicationWindowOpen").value(true));

        // Cross-branch (CSAI), DRAFT, and disabled-company drives denied with 403
        mockMvc.perform(get("/api/v1/drives/open/{id}", openCsaiId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/drives/open/{id}", draftCseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/drives/open/{id}", disabledCoDriveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());

        // Cross-branch eligibility check denied with 403 without exposing jobTitle/companyName
        mockMvc.perform(get("/api/v1/drives/{id}/eligibility", openCsaiId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.jobTitle").doesNotExist());
        mockMvc.perform(get("/api/v1/drives/{id}/eligibility", openCseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true));

        // 2. Valid application succeeds before deadline; then drive deadline expires & scheduler closes it automatically
        ApplyDriveRequest applyReq = new ApplyDriveRequest();
        applyReq.setDriveId(openCseId);
        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(applyReq)))
                .andExpect(status().isCreated());
        long appCountBefore = applicationRepository.findAll().stream()
                .filter(a -> a.getDrive().getId().equals(openCseId))
                .count();

        // Seed an expired OPEN drive and invoke scheduler (leaving future openCsaiId, draftCseId intact)
        PlacementDrive openCseEntity = driveRepository.findById(openCseId).orElseThrow();
        openCseEntity.setApplicationClosingDate(LocalDateTime.now().minusMinutes(5));
        driveRepository.saveAndFlush(openCseEntity);

        driveClosureScheduler.closeExpiredDrives();
        assertThat(driveRepository.findById(openCseId).orElseThrow().getStatus()).isEqualTo(DriveStatus.CLOSED);
        assertThat(driveRepository.findById(openCsaiId).orElseThrow().getStatus()).isEqualTo(DriveStatus.OPEN);
        assertThat(driveRepository.findById(draftCseId).orElseThrow().getStatus()).isEqualTo(DriveStatus.DRAFT);
        assertThat(applicationRepository.findAll().stream()
                .filter(a -> a.getDrive().getId().equals(openCseId))
                .count()).isEqualTo(appCountBefore);

        // Idempotent second run & closed drive rejects direct open lookup + new applications
        driveClosureScheduler.closeExpiredDrives();
        assertThat(driveRepository.findById(openCseId).orElseThrow().getStatus()).isEqualTo(DriveStatus.CLOSED);
        mockMvc.perform(get("/api/v1/drives/open/{id}", openCseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
    }
}
