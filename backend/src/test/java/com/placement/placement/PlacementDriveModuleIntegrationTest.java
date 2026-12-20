package com.placement.placement;

import com.fasterxml.jackson.databind.ObjectMapper;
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
}
