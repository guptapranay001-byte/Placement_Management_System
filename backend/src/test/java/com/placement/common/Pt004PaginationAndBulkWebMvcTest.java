package com.placement.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.attendance.controller.AttendanceController;
import com.placement.attendance.dto.BulkAttendanceRequest;
import com.placement.attendance.dto.BulkAttendanceRequest.BulkAttendanceItem;
import com.placement.attendance.dto.BulkAttendanceResponse;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.service.AttendanceService;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.response.PagedResponse;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.notification.controller.NotificationController;
import com.placement.notification.dto.CreateAnnouncementRequest;
import com.placement.notification.service.NotificationService;
import com.placement.security.CustomAccessDeniedHandler;
import com.placement.security.CustomUserDetailsService;
import com.placement.security.JwtAuthenticationEntryPoint;
import com.placement.security.JwtAuthenticationFilter;
import com.placement.security.JwtService;
import com.placement.security.SecurityErrorResponseWriter;
import com.placement.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(controllers = {NotificationController.class, AttendanceController.class})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class Pt004PaginationAndBulkWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private AttendanceService attendanceService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void pageableMaxPageSize_capsSizesAbove100AndAllowsNormalSizes() throws Exception {
        mockAdminAuth();
        when(notificationService.listMyNotifications(eq(1L), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));

        mockMvc.perform(get("/api/v1/notifications?page=0&size=250")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationService).listMyNotifications(eq(1L), any(), any(), any(), any(), any(), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(100);

        mockMvc.perform(get("/api/v1/notifications?page=0&size=25")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> normalCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationService, org.mockito.Mockito.times(2))
                .listMyNotifications(eq(1L), any(), any(), any(), any(), any(), normalCaptor.capture());
        assertThat(normalCaptor.getValue().getPageSize()).isEqualTo(25);
    }

    @Test
    void bulkAttendance_accepts500AndRejects501WithHttp400() throws Exception {
        mockAdminAuth();
        when(attendanceService.markBulkAttendance(eq(1L), any()))
                .thenReturn(BulkAttendanceResponse.builder().driveId(10L).totalMarked(500).build());

        mockMvc.perform(post("/api/v1/attendance/bulk")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildBulkRequest(500))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/attendance/bulk")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildBulkRequest(501))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.attendanceRecords").exists());
    }

    @Test
    void createAnnouncement_rejectsOver500RecipientUserIdsWithHttp400() throws Exception {
        mockAdminAuth();
        Set<Long> ids = new LinkedHashSet<>(501);
        for (long i = 1; i <= 501; i++) {
            ids.add(i);
        }
        CreateAnnouncementRequest request = CreateAnnouncementRequest.builder()
                .title("Important Update")
                .message("Batch size validation test.")
                .recipientUserIds(ids)
                .build();

        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.recipientUserIds").exists());
    }

    private void mockAdminAuth() {
        User user = new User();
        user.setId(1L);
        user.setFullName("Super Admin");
        user.setEmail("superadmin@college.edu");
        user.setPassword("encoded");
        user.setRole(UserRole.SUPER_ADMIN);
        user.setEnabled(true);
        user.setEmailVerified(true);
        UserPrincipal principal = UserPrincipal.from(user);
        when(jwtService.extractUsername("admin-token")).thenReturn("superadmin@college.edu");
        when(customUserDetailsService.loadUserByUsername("superadmin@college.edu")).thenReturn(principal);
        when(jwtService.isTokenValid("admin-token", principal)).thenReturn(true);
    }

    private BulkAttendanceRequest buildBulkRequest(int count) {
        BulkAttendanceRequest req = new BulkAttendanceRequest();
        req.setDriveId(10L);
        List<BulkAttendanceItem> items = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            BulkAttendanceItem item = new BulkAttendanceItem();
            item.setApplicationId((long) i);
            item.setStatus(AttendanceStatus.PRESENT);
            items.add(item);
        }
        req.setAttendanceRecords(items);
        return req;
    }
}
