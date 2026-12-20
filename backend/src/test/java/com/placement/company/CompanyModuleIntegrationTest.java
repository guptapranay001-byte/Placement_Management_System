package com.placement.company;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.dto.UpdateRecruiterInfoRequest;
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
