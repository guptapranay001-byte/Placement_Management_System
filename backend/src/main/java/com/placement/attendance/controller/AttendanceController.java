package com.placement.attendance.controller;

import com.placement.attendance.dto.*;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.service.AttendanceService;
import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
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
 * REST endpoints for Placement Drive Attendance marking, administration, drive summaries,
 * and authenticated student attendance history.
 */
@RestController
@RequestMapping("/api/v1/attendance")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Attendance", description = "Placement drive applicant attendance management and student history")
public class AttendanceController {

    private final AttendanceService attendanceService;

    // --- Admin Attendance Management ---

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: mark attendance for a single placement drive application (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Attendance recorded successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or ineligible application status"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or application outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Application not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Attendance already recorded for application")
    })
    public ResponseEntity<ApiResponse<AttendanceResponse>> markAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody MarkAttendanceRequest request
    ) {
        AttendanceResponse created = attendanceService.markAttendance(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Attendance recorded successfully", created));
    }

    @PostMapping("/bulk")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: atomically mark attendance for multiple applicants of one drive (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Bulk attendance recorded successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed, drive mismatch, or ineligible application status"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch record in batch"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Placement drive or application not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Attendance already recorded for one or more applications")
    })
    public ResponseEntity<ApiResponse<BulkAttendanceResponse>> markBulkAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody BulkAttendanceRequest request
    ) {
        BulkAttendanceResponse result = attendanceService.markBulkAttendance(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Bulk attendance recorded successfully", result));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: search and paginate attendance records with filters (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Attendance records fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<PagedResponse<AttendanceResponse>>> listAttendanceForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) Long applicationId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) AttendanceStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo,
            @RequestParam(required = false) String branch,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AttendanceResponse> page = attendanceService.listAttendanceForAdmin(
                principal.getId(), driveId, applicationId, studentId, status, dateFrom, dateTo, branch, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Attendance records fetched successfully", page));
    }

    @GetMapping("/{attendanceId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: view a single attendance record by ID (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Attendance record fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or record outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Attendance record not found")
    })
    public ResponseEntity<ApiResponse<AttendanceResponse>> getAttendanceForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long attendanceId
    ) {
        AttendanceResponse response = attendanceService.getAttendanceForAdmin(principal.getId(), attendanceId);
        return ResponseEntity.ok(ApiResponse.ok("Attendance record fetched successfully", response));
    }

    @PutMapping("/{attendanceId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: correct status or remarks on an existing attendance record (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Attendance updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or ineligible application status"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or record outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Attendance record not found")
    })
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
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Attendance record deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Attendance record not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long attendanceId
    ) {
        attendanceService.deleteAttendance(principal.getId(), attendanceId);
        return ResponseEntity.ok(ApiResponse.ok("Attendance record deleted successfully", null));
    }

    // --- Drive-wise Admin Endpoints ---

    @GetMapping("/drives/{driveId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: list attendance records for applicants of a drive (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Drive attendance fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or drive/branch outside scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Placement drive not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<AttendanceResponse>>> listDriveAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long driveId,
            @RequestParam(required = false) AttendanceStatus status,
            @RequestParam(required = false) String branch,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AttendanceResponse> page = attendanceService.listDriveAttendance(
                principal.getId(), driveId, status, branch, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Drive attendance fetched successfully", page));
    }

    @GetMapping("/drives/{driveId}/summary")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: fetch aggregate attendance summary metrics for a placement drive (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Drive attendance summary fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid branch filter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or drive/branch outside scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Placement drive not found")
    })
    public ResponseEntity<ApiResponse<DriveAttendanceSummaryResponse>> getDriveAttendanceSummary(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long driveId,
            @RequestParam(required = false) String branch
    ) {
        DriveAttendanceSummaryResponse summary = attendanceService.getDriveAttendanceSummary(
                principal.getId(), driveId, branch
        );
        return ResponseEntity.ok(ApiResponse.ok("Drive attendance summary fetched successfully", summary));
    }

    // --- Student Endpoints ---

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: view own placement drive attendance history")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student attendance history fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<StudentAttendanceResponse>>> listMyAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) AttendanceStatus status,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<StudentAttendanceResponse> page = attendanceService.listMyAttendance(
                principal.getId(), driveId, status, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Student attendance history fetched successfully", page));
    }

    @GetMapping("/me/summary")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: fetch own aggregate placement drive attendance statistics")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student attendance summary fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<StudentAttendanceSummaryResponse>> getMyAttendanceSummary(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        StudentAttendanceSummaryResponse summary = attendanceService.getMyAttendanceSummary(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Student attendance summary fetched successfully", summary));
    }
}
