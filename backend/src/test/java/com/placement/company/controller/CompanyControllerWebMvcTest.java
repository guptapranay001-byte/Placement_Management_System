package com.placement.company.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.response.PagedResponse;
import com.placement.company.dto.*;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.service.CompanyService;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.security.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(controllers = CompanyController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class CompanyControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CompanyService companyService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void companyEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/companies/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void createOwnProfile_allowsCompanyAndReturns201() throws Exception {
        mockBearerAuth(20L, "hr@acme.com", UserRole.COMPANY, "company-token");

        CompanyProfileResponse response = CompanyProfileResponse.builder()
                .id(1L)
                .userId(20L)
                .companyName("Acme Cloud Labs")
                .verificationStatus(CompanyVerificationStatus.PENDING)
                .build();

        when(companyService.createOwnProfile(eq(20L), any(CompanyProfileRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.companyName").value("Acme Cloud Labs"));
    }

    @Test
    void createOwnProfile_returnsValidationErrorsForInvalidFields() throws Exception {
        mockBearerAuth(20L, "hr@acme.com", UserRole.COMPANY, "company-token");

        CompanyProfileRequest invalid = buildValidRequest();
        invalid.setCompanyName("");
        invalid.setWebsite("not-a-url");
        invalid.setContactEmail("bad-email");

        mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.companyName").exists())
                .andExpect(jsonPath("$.validationErrors.website").exists())
                .andExpect(jsonPath("$.validationErrors.contactEmail").exists());
    }

    @Test
    void companySelfEndpoints_forbidStudentAndAdminRoles() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");

        mockMvc.perform(get("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void adminEndpoints_forbidCompanyAndStudentAndAllowAdmin() throws Exception {
        mockBearerAuth(20L, "hr@acme.com", UserRole.COMPANY, "company-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");

        mockMvc.perform(get("/api/v1/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());

        CompanySummaryResponse summary = CompanySummaryResponse.builder()
                .id(1L)
                .userId(20L)
                .companyName("Acme Cloud Labs")
                .verificationStatus(CompanyVerificationStatus.PENDING)
                .build();
        when(companyService.listCompanies(any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(summary))));

        mockMvc.perform(get("/api/v1/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].companyName").value("Acme Cloud Labs"));
    }

    @Test
    void adminVerificationAndDelete_workForAdminAndBlockCompany() throws Exception {
        mockBearerAuth(20L, "hr@acme.com", UserRole.COMPANY, "company-token");
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");

        CompanyVerificationRequest verifyReq = new CompanyVerificationRequest();
        verifyReq.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        verifyReq.setVerificationRemarks("Approved by placement cell");

        mockMvc.perform(patch("/api/v1/companies/1/verification")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isForbidden());

        when(companyService.updateVerificationStatus(eq(1L), eq(1L), any(CompanyVerificationRequest.class)))
                .thenReturn(CompanyProfileResponse.builder()
                        .id(1L)
                        .verificationStatus(CompanyVerificationStatus.VERIFIED)
                        .verifiedByUserId(1L)
                        .build());

        mockMvc.perform(patch("/api/v1/companies/1/verification")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.verifiedByUserId").value(1));

        mockMvc.perform(delete("/api/v1/companies/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void unprofiledUsersAndAccountStatus_allowSuperAdminAndBlockBranchAdminAndCompany() throws Exception {
        mockBearerAuth(1L, "super@college.edu", UserRole.SUPER_ADMIN, "super-token");
        mockBearerAuth(2L, "it.admin@college.edu", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(20L, "hr@acme.com", UserRole.COMPANY, "company-token");

        mockMvc.perform(get("/api/v1/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/companies/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/companies/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        when(companyService.listUnprofiledCompanyUsers(eq("acme"), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(
                        UnprofiledCompanyUserResponse.builder()
                                .userId(30L)
                                .fullName("Acme Recruiter")
                                .email("recruiter@acme.com")
                                .enabled(true)
                                .build()
                ))));

        mockMvc.perform(get("/api/v1/companies/unprofiled-users")
                        .param("search", "acme")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].userId").value(30))
                .andExpect(jsonPath("$.data.content[0].password").doesNotExist());

        CompanyAccountStatusRequest statusReq = new CompanyAccountStatusRequest();
        statusReq.setEnabled(false);

        mockMvc.perform(patch("/api/v1/companies/1/account-status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isForbidden());

        when(companyService.updateCompanyAccountStatus(eq(1L), any(CompanyAccountStatusRequest.class)))
                .thenReturn(CompanyProfileResponse.builder()
                        .id(1L)
                        .userId(20L)
                        .accountEnabled(false)
                        .build());

        mockMvc.perform(patch("/api/v1/companies/1/account-status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountEnabled").value(false));
    }

    private void mockBearerAuth(Long userId, String email, UserRole role, String token) {
        User user = new User();
        user.setId(userId);
        user.setFullName(role.name() + " User");
        user.setEmail(email);
        user.setPassword("hashed");
        user.setRole(role);
        user.setEnabled(true);
        UserPrincipal principal = UserPrincipal.from(user);

        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(principal);
        when(jwtService.isTokenValid(token, principal)).thenReturn(true);
    }

    private CompanyProfileRequest buildValidRequest() {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("Meera Nair");
        recruiter.setDesignation("Campus Hiring Lead");
        recruiter.setEmail("meera@acme.com");

        CompanyProfileRequest request = new CompanyProfileRequest();
        request.setCompanyName("Acme Cloud Labs");
        request.setIndustry("Software");
        request.setWebsite("https://acme.com");
        request.setLocation("Bengaluru");
        request.setCompanySize(CompanySize.LARGE_1001_5000);
        request.setContactEmail("careers@acme.com");
        request.setRecruiterInfo(recruiter);
        return request;
    }
}
