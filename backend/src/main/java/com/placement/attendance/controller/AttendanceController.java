package com.placement.attendance.controller;

import com.placement.attendance.dto.*;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.service.AttendanceService;
import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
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
 * REST endpoints for Placement Drive Attendance marking, administration, drive summaries,
 * and authenticated student attendance history.
 */
@RestController
@RequestMapping("/api/v1/attendance")
@RequiredArgsConstructor
@Tag(name = "Attendance", description = "Placement drive applicant attendance management and student history")
public class AttendanceController {

    private final AttendanceService attendanceService;

    // --- Admin Attendance Management ---

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: mark attendance for a single placement drive application")
    public ResponseEntity<ApiResponse<AttendanceResponse>> markAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody MarkAttendanceRequest request
    ) {
        AttendanceResponse created = attendanceService.markAttendance(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Attendance recorded successfully", created));
    }

    @PostMapping("/bulk")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: atomically mark attendance for multiple applicants of one drive")
    public ResponseEntity<ApiResponse<BulkAttendanceResponse>> markBulkAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody BulkAttendanceRequest request
    ) {
        BulkAttendanceResponse result = attendanceService.markBulkAttendance(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Bulk attendance recorded successfully", result));
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: search and paginate attendance records with filters")
    public ResponseEntity<ApiResponse<PagedResponse<AttendanceResponse>>> listAttendanceForAdmin(
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) Long applicationId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) AttendanceStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AttendanceResponse> page = attendanceService.listAttendanceForAdmin(
                driveId, applicationId, studentId, status, dateFrom, dateTo, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Attendance records fetched successfully", page));
    }

    @GetMapping("/{attendanceId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: view a single attendance record by ID")
    public ResponseEntity<ApiResponse<AttendanceResponse>> getAttendanceForAdmin(@PathVariable Long attendanceId) {
        AttendanceResponse response = attendanceService.getAttendanceForAdmin(attendanceId);
        return ResponseEntity.ok(ApiResponse.ok("Attendance record fetched successfully", response));
    }

    @PutMapping("/{attendanceId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: correct status or remarks on an existing attendance record")
    public ResponseEntity<ApiResponse<AttendanceResponse>> updateAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long attendanceId,
            @Valid @RequestBody UpdateAttendanceRequest request
    ) {
        AttendanceResponse updated = attendanceService.updateAttendance(principal.getId(), attendanceId, request);
        return ResponseEntity.ok(ApiResponse.ok("Attendance updated successfully", updated));
    }

    @DeleteMapping("/{attendanceId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete an attendance record")
    public ResponseEntity<ApiResponse<Void>> deleteAttendance(@PathVariable Long attendanceId) {
        attendanceService.deleteAttendance(attendanceId);
        return ResponseEntity.ok(ApiResponse.ok("Attendance record deleted successfully", null));
    }

    // --- Drive-wise Admin Endpoints ---

    @GetMapping("/drives/{driveId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: list attendance records for all marked applicants of a drive")
    public ResponseEntity<ApiResponse<PagedResponse<AttendanceResponse>>> listDriveAttendance(
            @PathVariable Long driveId,
            @RequestParam(required = false) AttendanceStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AttendanceResponse> page = attendanceService.listDriveAttendance(driveId, status, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Drive attendance fetched successfully", page));
    }

    @GetMapping("/drives/{driveId}/summary")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: fetch aggregate attendance summary metrics for a placement drive")
    public ResponseEntity<ApiResponse<DriveAttendanceSummaryResponse>> getDriveAttendanceSummary(
            @PathVariable Long driveId
    ) {
        DriveAttendanceSummaryResponse summary = attendanceService.getDriveAttendanceSummary(driveId);
        return ResponseEntity.ok(ApiResponse.ok("Drive attendance summary fetched successfully", summary));
    }

    // --- Student Endpoints ---

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: view own placement drive attendance history")
    public ResponseEntity<ApiResponse<PagedResponse<StudentAttendanceResponse>>> listMyAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) AttendanceStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<StudentAttendanceResponse> page = attendanceService.listMyAttendance(
                principal.getId(), driveId, status, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Student attendance history fetched successfully", page));
    }

    @GetMapping("/me/summary")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: fetch own aggregate placement drive attendance statistics")
    public ResponseEntity<ApiResponse<StudentAttendanceSummaryResponse>> getMyAttendanceSummary(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        StudentAttendanceSummaryResponse summary = attendanceService.getMyAttendanceSummary(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Student attendance summary fetched successfully", summary));
    }
}
