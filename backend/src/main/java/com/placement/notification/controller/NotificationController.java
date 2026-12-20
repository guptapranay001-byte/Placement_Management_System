package com.placement.notification.controller;

import com.placement.auth.entity.UserRole;
import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.notification.dto.*;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.service.NotificationService;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * REST endpoints for user notification inbox management and administrative announcements.
 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications", description = "In-app notifications, unread counters, and admin announcements")
public class NotificationController {

    private final NotificationService notificationService;

    // --- Common Authenticated User Endpoints (SUPER_ADMIN, BRANCH_ADMIN, STUDENT, COMPANY) ---

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Get current user's notifications with optional filters and pagination")
    public ResponseEntity<ApiResponse<PagedResponse<NotificationResponse>>> listMyNotifications(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) NotificationType notificationType,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<NotificationResponse> page = notificationService.listMyNotifications(
                principal.getId(), notificationType, isRead, dateFrom, dateTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Notifications fetched successfully", page));
    }

    @GetMapping("/{notificationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Get details of one notification belonging to current user")
    public ResponseEntity<ApiResponse<NotificationResponse>> getMyNotification(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long notificationId
    ) {
        NotificationResponse response = notificationService.getMyNotification(principal.getId(), notificationId);
        return ResponseEntity.ok(ApiResponse.ok("Notification fetched successfully", response));
    }

    @GetMapping("/unread-count")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Get current user's unread notification count")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getUnreadCount(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UnreadCountResponse response = notificationService.getUnreadCount(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Unread notification count fetched successfully", response));
    }

    @PatchMapping("/{notificationId}/read")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Mark a notification belonging to current user as read (idempotent)")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long notificationId
    ) {
        NotificationResponse response = notificationService.markAsRead(principal.getId(), notificationId);
        return ResponseEntity.ok(ApiResponse.ok("Notification marked as read", response));
    }

    @PatchMapping("/read-all")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Mark all unread notifications belonging to current user as read")
    public ResponseEntity<ApiResponse<BulkNotificationActionResponse>> markAllAsRead(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        BulkNotificationActionResponse response = notificationService.markAllAsRead(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("All unread notifications marked as read", response));
    }

    @DeleteMapping("/{notificationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Delete a notification belonging to current user")
    public ResponseEntity<ApiResponse<Void>> deleteMyNotification(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long notificationId
    ) {
        notificationService.deleteMyNotification(principal.getId(), notificationId);
        return ResponseEntity.ok(ApiResponse.ok("Notification deleted successfully", null));
    }

    @DeleteMapping("/read")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Delete all read notifications belonging to current user")
    public ResponseEntity<ApiResponse<BulkNotificationActionResponse>> deleteReadNotifications(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        BulkNotificationActionResponse response = notificationService.deleteReadNotifications(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Read notifications deleted successfully", response));
    }

    // --- Admin Endpoints ---

    @PostMapping("/admin/announcements")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: create and broadcast an announcement to selected roles and/or users")
    public ResponseEntity<ApiResponse<AnnouncementResponse>> createAnnouncement(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateAnnouncementRequest request
    ) {
        AnnouncementResponse created = notificationService.createAnnouncement(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Announcement sent successfully", created));
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: view notifications across the system with filters and pagination")
    public ResponseEntity<ApiResponse<PagedResponse<AdminNotificationResponse>>> listAllNotificationsForAdmin(
            @RequestParam(required = false) Long recipientUserId,
            @RequestParam(required = false) UserRole recipientRole,
            @RequestParam(required = false) NotificationType notificationType,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AdminNotificationResponse> page = notificationService.listAllNotificationsForAdmin(
                recipientUserId, recipientRole, notificationType, isRead, dateFrom, dateTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("System notifications fetched successfully", page));
    }

    @GetMapping("/admin/announcements")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: view history of sent announcements")
    public ResponseEntity<ApiResponse<PagedResponse<AnnouncementResponse>>> listAnnouncementsForAdmin(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AnnouncementResponse> page = notificationService.listAnnouncementsForAdmin(pageable);
        return ResponseEntity.ok(ApiResponse.ok("Announcements fetched successfully", page));
    }
}
