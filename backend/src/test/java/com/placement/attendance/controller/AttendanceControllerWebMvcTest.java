package com.placement.attendance.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.attendance.dto.*;
import com.placement.attendance.dto.BulkAttendanceRequest.BulkAttendanceItem;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.service.AttendanceService;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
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

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@WebMvcTest(controllers = AttendanceController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class AttendanceControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AttendanceService attendanceService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void attendanceEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/attendance"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/attendance/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpoints_enforceAdminRoleAndValidatePayloads() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "branch.cse@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        AttendanceResponse sample = AttendanceResponse.builder()
                .id(5L)
                .applicationId(101L)
                .status(AttendanceStatus.PRESENT)
                .build();

        when(attendanceService.markAttendance(any(), any())).thenReturn(sample);
        when(attendanceService.markBulkAttendance(any(), any()))
                .thenReturn(BulkAttendanceResponse.builder().driveId(10L).totalMarked(1).records(List.of(sample)).build());
        when(attendanceService.listAttendanceForAdmin(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(sample))));
        when(attendanceService.getAttendanceForAdmin(any(), eq(5L))).thenReturn(sample);
        when(attendanceService.updateAttendance(any(), eq(5L), any())).thenReturn(sample);
        doNothing().when(attendanceService).deleteAttendance(eq(1L), eq(5L));
        when(attendanceService.listDriveAttendance(any(), eq(10L), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(sample))));
        when(attendanceService.getDriveAttendanceSummary(any(), eq(10L), any()))
                .thenReturn(DriveAttendanceSummaryResponse.builder()
                        .driveId(10L).totalApplicants(2).totalMarked(1).totalPresent(1).totalAbsent(0)
                        .unmarkedCount(1).attendanceCompletionPercentage(new BigDecimal("50.00"))
                        .appearancePercentage(new BigDecimal("50.00")).build());

        MarkAttendanceRequest markReq = new MarkAttendanceRequest();
        markReq.setApplicationId(101L);
        markReq.setStatus(AttendanceStatus.PRESENT);

        BulkAttendanceItem item = new BulkAttendanceItem();
        item.setApplicationId(101L);
        item.setStatus(AttendanceStatus.PRESENT);
        BulkAttendanceRequest bulkReq = new BulkAttendanceRequest();
        bulkReq.setDriveId(10L);
        bulkReq.setAttendanceRecords(List.of(item));

        UpdateAttendanceRequest updateReq = new UpdateAttendanceRequest();
        updateReq.setStatus(AttendanceStatus.ABSENT);

        // Student and Company forbidden from all Admin endpoints
        for (String token : List.of("student-token", "company-token")) {
            mockMvc.perform(post("/api/v1/attendance")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(markReq)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/v1/attendance/bulk")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(bulkReq)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/attendance")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/attendance/drives/10")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/attendance/drives/10/summary")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/v1/attendance/5")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        // Admin succeeds
        mockMvc.perform(post("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(markReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PRESENT"));

        mockMvc.perform(post("/api/v1/attendance/bulk")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bulkReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalMarked").value(1));

        mockMvc.perform(get("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/attendance/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/attendance/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/attendance/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/attendance/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/attendance/drives/10/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unmarkedCount").value(1));
        mockMvc.perform(get("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk());

        // Bean validation failure
        mockMvc.perform(post("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.applicationId").exists())
                .andExpect(jsonPath("$.validationErrors.status").exists());
    }

    @Test
    void studentEndpoints_allowOnlyStudentAndForbidAdminAndCompany() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        when(attendanceService.listMyAttendance(eq(10L), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(
                        StudentAttendanceResponse.builder().id(1L).status(AttendanceStatus.PRESENT).build()
                ))));
        when(attendanceService.getMyAttendanceSummary(10L))
                .thenReturn(StudentAttendanceSummaryResponse.builder()
                        .totalDrivesAppliedFor(3)
                        .totalDrivesWithAttendanceMarked(2)
                        .totalDrivesAppearedFor(2)
                        .totalDrivesMarkedAbsent(0)
                        .pendingUnmarkedAttendanceCount(1)
                        .overallAppearancePercentage(new BigDecimal("100.00"))
                        .build());

        mockMvc.perform(get("/api/v1/attendance/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].status").value("PRESENT"));

        mockMvc.perform(get("/api/v1/attendance/me/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.overallAppearancePercentage").value(100.0));

        for (String token : List.of("admin-token", "company-token")) {
            mockMvc.perform(get("/api/v1/attendance/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/attendance/me/summary")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());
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
