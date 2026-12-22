package com.placement.company;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.LoginPortal;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RefreshTokenRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.company.dto.*;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompanyModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void fullCompanyLifecycleAndAdminVerification_succeedsEndToEnd() throws Exception {
        // 1. Register company user via Phase 1 Auth endpoint
        RegisterRequest registerReq = new RegisterRequest();
        registerReq.setFullName("Nova Corp HR");
        registerReq.setEmail("hr@novacorp.io");
        registerReq.setPassword("CompanyPass@123");
        registerReq.setRole(UserRole.COMPANY);

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isCreated())
                .andReturn();

        String companyToken = objectMapper.readTree(registerResult.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        // 2. Create company profile
        CompanyProfileRequest createReq = buildProfileRequest("Nova Corp", "https://novacorp.io");
        MvcResult createResult = mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.companyName").value("Nova Corp"))
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andReturn();

        long companyId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 3. Fetch own profile & update recruiter details
        mockMvc.perform(get("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountEmail").value("hr@novacorp.io"));

        UpdateRecruiterInfoRequest recruiterUpdate = new UpdateRecruiterInfoRequest();
        RecruiterInfoDto newRecruiter = new RecruiterInfoDto();
        newRecruiter.setName("Siddharth Joshi");
        newRecruiter.setDesignation("University Relations Manager");
        newRecruiter.setEmail("siddharth@novacorp.io");
        newRecruiter.setPhone("+91 9810098100");
        recruiterUpdate.setRecruiterInfo(newRecruiter);

        mockMvc.perform(patch("/api/v1/companies/me/recruiter")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recruiterUpdate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recruiterInfo.name").value("Siddharth Joshi"));

        // 4. Seed Admin & login
        User admin = new User();
        admin.setFullName("Placement Admin");
        admin.setEmail("admin.phase3@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        User savedAdmin = userRepository.save(admin);

        LoginRequest adminLogin = new LoginRequest();
        adminLogin.setEmail("admin.phase3@college.edu");
        adminLogin.setPassword("AdminPass@123");

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogin)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String adminToken = loginJson.path("data").path("accessToken").asText();

        // 5. Admin lists and verifies company
        mockMvc.perform(get("/api/v1/companies")
                        .param("industry", "AI & Analytics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        CompanyVerificationRequest verifyReq = new CompanyVerificationRequest();
        verifyReq.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        verifyReq.setVerificationRemarks("GST and company domain verified");

        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.verifiedByUserId").value(savedAdmin.getId()));

        // 6. Company changes website -> automatically resets status to PENDING for re-verification
        CompanyProfileRequest changedIdentity = buildProfileRequest("Nova Corp", "https://nova-new.io");
        mockMvc.perform(put("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changedIdentity)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.verifiedByUserId").isEmpty());
    }

    @Test
    void phase4bHardening_enforcesSortAllowlistUnprofiledLookupBranchIsolationAndAccountDeactivation() throws Exception {
        User superAdmin = new User();
        superAdmin.setFullName("Super Admin");
        superAdmin.setEmail("super.company.p4b@college.edu");
        superAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        superAdmin.setRole(UserRole.SUPER_ADMIN);
        superAdmin.setEnabled(true);
        userRepository.save(superAdmin);

        User branchAdmin = new User();
        branchAdmin.setFullName("IT Branch Admin");
        branchAdmin.setEmail("it.admin.p4b@college.edu");
        branchAdmin.setPassword(passwordEncoder.encode("AdminPass@123"));
        branchAdmin.setRole(UserRole.BRANCH_ADMIN);
        branchAdmin.setInstitution(Institution.JECRC_FOUNDATION);
        branchAdmin.setBranch(DepartmentBranch.IT);
        branchAdmin.setEnabled(true);
        userRepository.save(branchAdmin);

        User studentUser = new User();
        studentUser.setFullName("Student User");
        studentUser.setEmail("student.it27@jecrc.ac.in");
        studentUser.setPassword(passwordEncoder.encode("Pass@123"));
        studentUser.setRole(UserRole.STUDENT);
        studentUser.setInstitution(Institution.JECRC_FOUNDATION);
        studentUser.setBranch(DepartmentBranch.IT);
        studentUser.setEnabled(true);
        userRepository.save(studentUser);

        // Register two COMPANY users: one will create a profile, one remains unprofiled
        RegisterRequest profiledReg = new RegisterRequest();
        profiledReg.setFullName("Alpha HR");
        profiledReg.setEmail("alpha.p4b@alpha.io");
        profiledReg.setPassword("CompanyPass@123");
        profiledReg.setRole(UserRole.COMPANY);
        MvcResult alphaAuth = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profiledReg)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode alphaJson = objectMapper.readTree(alphaAuth.getResponse().getContentAsString()).path("data");
        String alphaToken = alphaJson.path("accessToken").asText();
        String alphaRefresh = alphaJson.path("refreshToken").asText();

        RegisterRequest unprofiledReg = new RegisterRequest();
        unprofiledReg.setFullName("Beta Recruiter");
        unprofiledReg.setEmail("beta.p4b@beta.io");
        unprofiledReg.setPassword("CompanyPass@123");
        unprofiledReg.setRole(UserRole.COMPANY);
        MvcResult betaAuth = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unprofiledReg)))
                .andExpect(status().isCreated())
                .andReturn();
        long betaUserId = objectMapper.readTree(betaAuth.getResponse().getContentAsString())
                .path("data").path("user").path("id").asLong();

        // Alpha creates profile; duplicate creation for Alpha returns 409
        MvcResult createdAlpha = mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildProfileRequest("Alpha Corp", "https://alpha.io"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accountEnabled").value(true))
                .andReturn();
        long alphaCompanyId = objectMapper.readTree(createdAlpha.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildProfileRequest("Alpha Corp 2", "https://alpha2.io"))))
                .andExpect(status().isConflict());

        // Login Super Admin & Branch Admin
        String superToken = login(superAdmin.getEmail(), "AdminPass@123", LoginPortal.ADMIN);
        String branchToken = login(branchAdmin.getEmail(), "AdminPass@123", LoginPortal.ADMIN);

        // BRANCH_ADMIN cannot access /api/v1/companies or /unprofiled-users or /account-status
        mockMvc.perform(get("/api/v1/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + branchToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/companies/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + branchToken))
                .andExpect(status().isForbidden());

        // Invalid sort rejected with 400
        mockMvc.perform(get("/api/v1/companies")
                        .param("sort", "user.password,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isBadRequest());

        // Unprofiled lookup returns only Beta (excludes Alpha, Student, Admins) without sensitive fields
        MvcResult unprofiledRes = mockMvc.perform(get("/api/v1/companies/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].userId").value(betaUserId))
                .andReturn();
        org.assertj.core.api.Assertions.assertThat(unprofiledRes.getResponse().getContentAsString())
                .doesNotContain("password")
                .doesNotContain("refreshToken")
                .doesNotContain("accessToken");

        // Disable Alpha account -> revokes refresh token & blocks login, while keeping company record
        CompanyAccountStatusRequest disableReq = new CompanyAccountStatusRequest();
        disableReq.setEnabled(false);
        mockMvc.perform(patch("/api/v1/companies/{id}/account-status", alphaCompanyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disableReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountEnabled").value(false));

        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(alphaRefresh);
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized());

        LoginRequest disabledLogin = new LoginRequest();
        disabledLogin.setEmail("alpha.p4b@alpha.io");
        disabledLogin.setPassword("CompanyPass@123");
        disabledLogin.setExpectedPortal(LoginPortal.COMPANY);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disabledLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        // Re-enable Alpha account -> login succeeds again
        CompanyAccountStatusRequest enableReq = new CompanyAccountStatusRequest();
        enableReq.setEnabled(true);
        mockMvc.perform(patch("/api/v1/companies/{id}/account-status", alphaCompanyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(enableReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountEnabled").value(true));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disabledLogin)))
                .andExpect(status().isOk());
    }

    private String login(String email, String password, LoginPortal portal) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        req.setExpectedPortal(portal);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }

    private CompanyProfileRequest buildProfileRequest(String name, String website) {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("Ritu Kapoor");
        recruiter.setDesignation("Talent Acquisition Lead");
        recruiter.setEmail("ritu@novacorp.io");
        recruiter.setPhone("+91 9811122334");

        CompanyProfileRequest request = new CompanyProfileRequest();
        request.setCompanyName(name);
        request.setIndustry("AI & Analytics");
        request.setWebsite(website);
        request.setDescription("Applied AI engineering organization.");
        request.setLocation("Pune, India");
        request.setCompanySize(CompanySize.MEDIUM_201_1000);
        request.setContactEmail("campus@novacorp.io");
        request.setContactNumber("+91 2012345678");
        request.setLogoUrl("https://novacorp.io/logo.png");
        request.setRecruiterInfo(recruiter);
        return request;
    }
}
