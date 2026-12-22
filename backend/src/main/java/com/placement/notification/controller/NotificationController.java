package com.placement.notification.controller;

import com.placement.auth.entity.UserRole;
import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.notification.dto.*;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.service.NotificationService;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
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
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Notifications", description = "In-app notifications, unread counters, and admin announcements")
public class NotificationController {

    private final NotificationService notificationService;

    // --- Common Authenticated User Endpoints (SUPER_ADMIN, BRANCH_ADMIN, STUDENT, COMPANY) ---

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Get current user's notifications with optional filters and pagination")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Notifications fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    })
    public ResponseEntity<ApiResponse<PagedResponse<NotificationResponse>>> listMyNotifications(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) NotificationType notificationType,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo,
            @RequestParam(required = false) String search,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<NotificationResponse> page = notificationService.listMyNotifications(
                principal.getId(), notificationType, isRead, dateFrom, dateTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Notifications fetched successfully", page));
    }

    @GetMapping("/{notificationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Get details of one notification belonging to current user")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Notification fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Notification not found")
    })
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
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Unread notification count fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    })
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getUnreadCount(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UnreadCountResponse response = notificationService.getUnreadCount(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Unread notification count fetched successfully", response));
    }

    @PatchMapping("/{notificationId}/read")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Mark a notification belonging to current user as read (idempotent)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Notification marked as read"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Notification not found")
    })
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
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "All unread notifications marked as read"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    })
    public ResponseEntity<ApiResponse<BulkNotificationActionResponse>> markAllAsRead(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        BulkNotificationActionResponse response = notificationService.markAllAsRead(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("All unread notifications marked as read", response));
    }

    @DeleteMapping("/{notificationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN', 'STUDENT', 'COMPANY')")
    @Operation(summary = "Delete a notification belonging to current user")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Notification deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Notification not found")
    })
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
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Read notifications deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied")
    })
    public ResponseEntity<ApiResponse<BulkNotificationActionResponse>> deleteReadNotifications(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        BulkNotificationActionResponse response = notificationService.deleteReadNotifications(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Read notifications deleted successfully", response));
    }

    // --- Admin Endpoints ---

    @PostMapping("/admin/announcements")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: create and broadcast an announcement (branch-scoped STUDENT targets for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Announcement sent successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or invalid target audience"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch/non-student target denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "One or more target recipient users not found")
    })
    public ResponseEntity<ApiResponse<AnnouncementResponse>> createAnnouncement(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateAnnouncementRequest request
    ) {
        AnnouncementResponse created = notificationService.createAnnouncement(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Announcement sent successfully", created));
    }

    @PutMapping("/admin/announcements/{announcementId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: edit an announcement (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Announcement updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or invalid notification type/actionUrl"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or announcement outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Announcement not found")
    })
    public ResponseEntity<ApiResponse<AnnouncementResponse>> updateAnnouncement(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long announcementId,
            @Valid @RequestBody UpdateAnnouncementRequest request
    ) {
        AnnouncementResponse updated = notificationService.updateAnnouncement(
                principal.getId(), announcementId, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Announcement updated successfully", updated));
    }

    @DeleteMapping("/admin/announcements/{announcementId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: delete an announcement and its delivered notification copies (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Announcement deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or announcement outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Announcement not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteAnnouncement(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long announcementId
    ) {
        notificationService.deleteAnnouncement(principal.getId(), announcementId);
        return ResponseEntity.ok(ApiResponse.ok("Announcement deleted successfully", null));
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: view notifications across the system with filters and pagination")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "System notifications fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required")
    })
    public ResponseEntity<ApiResponse<PagedResponse<AdminNotificationResponse>>> listAllNotificationsForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long recipientUserId,
            @RequestParam(required = false) UserRole recipientRole,
            @RequestParam(required = false) NotificationType notificationType,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo,
            @RequestParam(required = false) String search,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AdminNotificationResponse> page = notificationService.listAllNotificationsForAdmin(
                principal.getId(), recipientUserId, recipientRole, notificationType, isRead, dateFrom, dateTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("System notifications fetched successfully", page));
    }

    @GetMapping("/admin/announcements")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: view history of sent announcements (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Announcements fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid pagination or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required")
    })
    public ResponseEntity<ApiResponse<PagedResponse<AnnouncementResponse>>> listAnnouncementsForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AnnouncementResponse> page = notificationService.listAnnouncementsForAdmin(
                principal.getId(), pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Announcements fetched successfully", page));
    }
}
