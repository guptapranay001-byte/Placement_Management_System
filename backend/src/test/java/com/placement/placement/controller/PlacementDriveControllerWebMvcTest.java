package com.placement.placement.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.response.PagedResponse;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.placement.dto.*;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.service.PlacementDriveService;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(controllers = PlacementDriveController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class PlacementDriveControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PlacementDriveService driveService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void drivesEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/drives/open"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void adminEndpoints_allowAdminAndForbidStudentAndCompany() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        PlacementDriveResponse created = PlacementDriveResponse.builder()
                .id(1L)
                .companyId(5L)
                .jobTitle("Backend Engineer")
                .status(DriveStatus.OPEN)
                .build();
        when(driveService.createDrive(any(PlacementDriveRequest.class))).thenReturn(created);

        mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(1));

        mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildValidRequest())))
                .andExpect(status().isForbidden());
    }

    @Test
    void createDrive_returnsValidationErrorsForInvalidPayload() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");

        PlacementDriveRequest invalid = buildValidRequest();
        invalid.setVacancies(0);
        invalid.setMinCgpa(new BigDecimal("11.00"));
        invalid.setEligibleBranches(List.of());

        mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.vacancies").exists())
                .andExpect(jsonPath("$.validationErrors.minCgpa").exists())
                .andExpect(jsonPath("$.validationErrors.eligibleBranches").exists());
    }

    @Test
    void studentEndpoints_allowStudentAndForbidAdminAndCompany() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        PlacementDriveSummaryResponse summary = PlacementDriveSummaryResponse.builder()
                .id(1L)
                .jobTitle("Backend Engineer")
                .status(DriveStatus.OPEN)
                .build();
        when(driveService.listOpenDrivesForStudent(any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(summary))));

        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].jobTitle").value("Backend Engineer"));

        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/drives/open")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        DriveEligibilityResponse eligibility = DriveEligibilityResponse.builder()
                .driveId(1L)
                .studentId(100L)
                .eligible(true)
                .build();
        when(driveService.checkEligibility(10L, 1L)).thenReturn(eligibility);

        mockMvc.perform(get("/api/v1/drives/1/eligibility")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true));

        mockMvc.perform(get("/api/v1/drives/1/eligibility")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminStatusAndDeleteEndpoints_succeedForAdmin() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");

        DriveStatusUpdateRequest statusReq = new DriveStatusUpdateRequest();
        statusReq.setStatus(DriveStatus.CLOSED);

        when(driveService.updateDriveStatus(eq(1L), any(DriveStatusUpdateRequest.class)))
                .thenReturn(PlacementDriveResponse.builder().id(1L).status(DriveStatus.CLOSED).build());

        mockMvc.perform(patch("/api/v1/drives/1/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));

        mockMvc.perform(delete("/api/v1/drives/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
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

    private PlacementDriveRequest buildValidRequest() {
        PlacementDriveRequest request = new PlacementDriveRequest();
        request.setCompanyId(5L);
        request.setJobTitle("Backend Engineer");
        request.setJobDescription("Build REST APIs and microservices in Java 21.");
        request.setJobLocation("Bengaluru");
        request.setWorkMode(WorkMode.HYBRID);
        request.setEmploymentType(EmploymentType.FULL_TIME);
        request.setCtcLpa(new BigDecimal("12.00"));
        request.setMinCgpa(new BigDecimal("7.50"));
        request.setMaxActiveBacklogs(0);
        request.setEligibleBranches(List.of("CSE"));
        request.setEligibleGraduationYears(List.of(2027));
        request.setRequiredSkills(List.of("Java"));
        request.setVacancies(5);
        request.setApplicationOpeningDate(LocalDateTime.now().minusHours(1));
        request.setApplicationClosingDate(LocalDateTime.now().plusDays(7));
        return request;
    }
}
