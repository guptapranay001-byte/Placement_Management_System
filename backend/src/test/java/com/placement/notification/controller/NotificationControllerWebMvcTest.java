package com.placement.notification.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.response.PagedResponse;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.notification.dto.*;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.service.NotificationService;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@WebMvcTest(controllers = NotificationController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class NotificationControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void endpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void userEndpoints_accessibleToStudentCompanyAndAdmin_withOwnershipEnforcement() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        NotificationResponse item = NotificationResponse.builder()
                .id(5L)
                .title("Offer Released")
                .message("New offer available.")
                .notificationType(NotificationType.OFFER_RELEASED)
                .isRead(false)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(notificationService.listMyNotifications(eq(10L), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(item))));
        when(notificationService.listMyNotifications(eq(20L), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(notificationService.getMyNotification(10L, 5L)).thenReturn(item);
        when(notificationService.getMyNotification(20L, 5L))
                .thenThrow(new ForbiddenOperationException("Not authorized"));
        when(notificationService.getUnreadCount(10L))
                .thenReturn(UnreadCountResponse.builder().unreadCount(1L).build());
        when(notificationService.markAsRead(10L, 5L))
                .thenReturn(NotificationResponse.builder().id(5L).isRead(true).build());
        when(notificationService.markAllAsRead(10L))
                .thenReturn(BulkNotificationActionResponse.builder().affectedCount(1L).build());
        doNothing().when(notificationService).deleteMyNotification(10L, 5L);
        when(notificationService.deleteReadNotifications(10L))
                .thenReturn(BulkNotificationActionResponse.builder().affectedCount(1L).build());

        mockMvc.perform(get("/api/v1/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .param("isRead", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(5))
                .andExpect(jsonPath("$.data.content[0].isRead").value(false));

        mockMvc.perform(get("/api/v1/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isEmpty());

        mockMvc.perform(get("/api/v1/notifications/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notifications/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));

        mockMvc.perform(patch("/api/v1/notifications/5/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));

        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affectedCount").value(1));

        mockMvc.perform(delete("/api/v1/notifications/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/notifications/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affectedCount").value(1));
    }

    @Test
    void adminEndpoints_enforceAdminRoleAndValidateAnnouncements() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "branch.cse@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        CreateAnnouncementRequest valid = CreateAnnouncementRequest.builder()
                .title("Drive Update")
                .message("New drive registration opens tomorrow.")
                .notificationType(NotificationType.PLACEMENT_ANNOUNCEMENT)
                .recipientRoles(Set.of(UserRole.STUDENT))
                .actionUrl("/student/drives")
                .build();

        AnnouncementResponse created = AnnouncementResponse.builder()
                .id(12L)
                .title("Drive Update")
                .message("New drive registration opens tomorrow.")
                .notificationType(NotificationType.PLACEMENT_ANNOUNCEMENT)
                .targetRoles("STUDENT")
                .recipientCount(42)
                .createdByUserId(1L)
                .createdByName("ADMIN User")
                .createdAt(LocalDateTime.now())
                .build();

        when(notificationService.createAnnouncement(any(), any())).thenReturn(created);
        when(notificationService.listAllNotificationsForAdmin(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(notificationService.listAnnouncementsForAdmin(any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(created))));
        when(notificationService.updateAnnouncement(any(), eq(12L), any())).thenReturn(created);
        doNothing().when(notificationService).deleteAnnouncement(any(), eq(12L));

        // Student and Company forbidden from all admin endpoints
        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/notifications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());

        // Admin succeeds
        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(12))
                .andExpect(jsonPath("$.data.recipientCount").value(42));

        mockMvc.perform(get("/api/v1/notifications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notifications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].title").value("Drive Update"));

        mockMvc.perform(get("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk());

        UpdateAnnouncementRequest updateReq = UpdateAnnouncementRequest.builder()
                .title("Updated Drive Update")
                .message("Updated message.")
                .notificationType(NotificationType.PLACEMENT_ANNOUNCEMENT)
                .build();
        mockMvc.perform(put("/api/v1/notifications/admin/announcements/12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/notifications/admin/announcements/12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk());

        // Invalid request body triggers 400 validation error
        CreateAnnouncementRequest blankReq = new CreateAnnouncementRequest();
        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.title").exists())
                .andExpect(jsonPath("$.validationErrors.message").exists());

        doThrow(new ForbiddenOperationException("Forbidden"))
                .when(notificationService).deleteMyNotification(10L, 999L);
        mockMvc.perform(delete("/api/v1/notifications/999")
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
