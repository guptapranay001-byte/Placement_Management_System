package com.placement.application.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplicationResponse;
import com.placement.application.dto.ApplicationSummaryResponse;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.service.ApplicationService;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.response.PagedResponse;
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
@WebMvcTest(controllers = ApplicationController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class ApplicationControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ApplicationService applicationService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void applicationEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/applications/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void studentEndpoints_succeedForStudentAndForbidAdminAndCompany() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        ApplyDriveRequest request = new ApplyDriveRequest();
        request.setDriveId(5L);

        ApplicationResponse created = ApplicationResponse.builder()
                .id(101L)
                .driveId(5L)
                .status(ApplicationStatus.APPLIED)
                .resumeAvailable(true)
                .build();
        when(applicationService.applyToDrive(eq(10L), any(ApplyDriveRequest.class))).thenReturn(created);
        when(applicationService.listMyApplications(eq(10L), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(
                        ApplicationSummaryResponse.builder().id(101L).driveId(5L).status(ApplicationStatus.APPLIED).build()
                ))));
        when(applicationService.getMyApplication(10L, 101L)).thenReturn(created);
        when(applicationService.withdrawMyApplication(10L, 101L)).thenReturn(
                ApplicationResponse.builder().id(101L).status(ApplicationStatus.WITHDRAWN).build()
        );

        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(101));

        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/applications/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(101));

        mockMvc.perform(get("/api/v1/applications/101")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/applications/101/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"));

        mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/applications/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminEndpoints_enforceAdminRole() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "branch.cse@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        UpdateApplicationStatusRequest statusReq = new UpdateApplicationStatusRequest();
        statusReq.setStatus(ApplicationStatus.UNDER_REVIEW);

        when(applicationService.listApplicationsForAdmin(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(applicationService.getApplicationForAdmin(any(), eq(101L)))
                .thenReturn(ApplicationResponse.builder().id(101L).status(ApplicationStatus.APPLIED).build());
        when(applicationService.updateApplicationStatusByAdmin(any(), eq(101L), any()))
                .thenReturn(ApplicationResponse.builder().id(101L).status(ApplicationStatus.UNDER_REVIEW).build());
        when(applicationService.listDriveApplicantsForAdmin(any(), eq(5L), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));

        mockMvc.perform(get("/api/v1/applications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/applications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/applications/admin/101")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/applications/admin/101/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"));

        mockMvc.perform(patch("/api/v1/applications/admin/101/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/applications/admin/drives/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/applications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/applications/admin/101/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    void companyEndpoints_enforceCompanyRoleAndPropagateOwnershipRejection() throws Exception {
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");

        UpdateApplicationStatusRequest req = new UpdateApplicationStatusRequest();
        req.setStatus(ApplicationStatus.SHORTLISTED);

        when(applicationService.listApplicationsForCompany(eq(20L), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(applicationService.listDriveApplicantsForCompany(eq(20L), eq(5L), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(applicationService.updateApplicationStatusByCompany(eq(20L), eq(101L), any()))
                .thenReturn(ApplicationResponse.builder().id(101L).status(ApplicationStatus.SHORTLISTED).build());
        when(applicationService.updateApplicationStatusByCompany(eq(20L), eq(999L), any()))
                .thenThrow(new ForbiddenOperationException("Not your company drive"));

        mockMvc.perform(get("/api/v1/applications/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/applications/company/drives/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/applications/company/101/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHORTLISTED"));

        mockMvc.perform(patch("/api/v1/applications/company/999/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/applications/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());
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
}
