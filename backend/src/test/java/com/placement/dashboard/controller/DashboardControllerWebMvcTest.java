package com.placement.dashboard.controller;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.response.PagedResponse;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.dashboard.dto.*;
import com.placement.dashboard.service.AnalyticsService;
import com.placement.dashboard.service.DashboardService;
import com.placement.security.*;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.VerificationStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@WebMvcTest(controllers = {DashboardController.class, AnalyticsController.class})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class DashboardControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DashboardService dashboardService;
    @MockitoBean
    private AnalyticsService analyticsService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void endpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/admin"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard/branch-admin"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/analytics/placement"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dashboardEndpoints_enforceRoleIsolationStrictly() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "branch.cse@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@acme.com", UserRole.COMPANY, "company-token");

        when(dashboardService.getAdminDashboard())
                .thenReturn(AdminDashboardResponse.builder()
                        .studentStatistics(AdminDashboardResponse.StudentStatistics.builder().totalRegisteredStudents(5).build())
                        .build());
        when(dashboardService.getBranchAdminDashboard(2L))
                .thenReturn(BranchAdminDashboardResponse.builder()
                        .assignedBranch("CSE")
                        .assignedBranchName("Computer Science & Engineering")
                        .build());
        when(dashboardService.getStudentDashboard(10L))
                .thenReturn(StudentDashboardResponse.builder()
                        .profile(StudentDashboardResponse.ProfileOverview.builder()
                                .studentId(100L)
                                .profileCompletionPercentage(80)
                                .verificationStatus(VerificationStatus.VERIFIED)
                                .placementStatus(PlacementStatus.UNPLACED)
                                .build())
                        .build());
        when(dashboardService.getCompanyDashboard(20L))
                .thenReturn(CompanyDashboardResponse.builder()
                        .companyInfo(CompanyDashboardResponse.CompanyInfo.builder().companyId(5L).companyName("Acme Corp").build())
                        .build());

        // Allowed roles succeed using @AuthenticationPrincipal
        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentStatistics.totalRegisteredStudents").value(5));

        mockMvc.perform(get("/api/v1/dashboard/branch-admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedBranch").value("CSE"));

        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile.studentId").value(100));

        mockMvc.perform(get("/api/v1/dashboard/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyInfo.companyName").value("Acme Corp"));

        // Cross-role requests return 403
        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/branch-admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/branch-admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/branch-admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void analyticsEndpoints_allowSuperAndBranchAdminAndForbidStudentAndCompany() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "branch.cse@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@acme.com", UserRole.COMPANY, "company-token");

        when(analyticsService.getPlacementAnalytics(any(), any()))
                .thenReturn(PlacementAnalyticsResponse.builder().overallPlacementPercentage(new BigDecimal("60.00")).build());
        when(analyticsService.getCompanyAnalytics(any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(analyticsService.getPackageAnalytics(any(), any()))
                .thenReturn(PackageAnalyticsResponse.builder().averageCtcLpa(new BigDecimal("14.50")).build());
        when(analyticsService.getRecruitmentTrends(any(), any()))
                .thenReturn(RecruitmentTrendsResponse.builder().monthlyTrends(List.of()).build());
        when(analyticsService.getApplicationAnalytics(any(), any()))
                .thenReturn(ApplicationAnalyticsResponse.builder().totalApplications(12L).build());

        for (String path : List.of(
                "/api/v1/analytics/placement",
                "/api/v1/analytics/companies",
                "/api/v1/analytics/packages",
                "/api/v1/analytics/recruitment-trends",
                "/api/v1/analytics/applications"
        )) {
            mockMvc.perform(get(path)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                    .andExpect(status().isOk());
            mockMvc.perform(get(path)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                            .param("graduationYear", "2027")
                            .param("branch", "CSE"))
                    .andExpect(status().isOk());
        }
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
