package com.placement.application.controller;

import com.placement.application.dto.ApplicationResponse;
import com.placement.application.dto.ApplicationSummaryResponse;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.service.ApplicationService;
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
 * REST endpoints for student drive applications, admin oversight, and company applicant workflows.
 */
@RestController
@RequestMapping("/api/v1/applications")
@RequiredArgsConstructor
@Tag(name = "Applications", description = "Student drive applications, admin management, and company applicant review")
public class ApplicationController {

    private final ApplicationService applicationService;

    // --- Student Endpoints ---

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: apply to an open placement drive")
    public ResponseEntity<ApiResponse<ApplicationResponse>> applyToDrive(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ApplyDriveRequest request
    ) {
        ApplicationResponse created = applicationService.applyToDrive(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Application submitted successfully", created));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: list authenticated student's applications with pagination")
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listMyApplications(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) Long driveId,
            @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listMyApplications(
                principal.getId(), status, driveId, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Applications fetched successfully", page));
    }

    @GetMapping("/{applicationId}")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: view details of an owned application")
    public ResponseEntity<ApiResponse<ApplicationResponse>> getMyApplication(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long applicationId
    ) {
        ApplicationResponse response = applicationService.getMyApplication(principal.getId(), applicationId);
        return ResponseEntity.ok(ApiResponse.ok("Application details fetched successfully", response));
    }

    @PatchMapping("/{applicationId}/withdraw")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: withdraw an active application")
    public ResponseEntity<ApiResponse<ApplicationResponse>> withdrawMyApplication(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long applicationId
    ) {
        ApplicationResponse response = applicationService.withdrawMyApplication(principal.getId(), applicationId);
        return ResponseEntity.ok(ApiResponse.ok("Application withdrawn successfully", response));
    }

    // --- Admin Endpoints ---

    @GetMapping("/admin")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: view all applications with filters and pagination")
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listApplicationsForAdmin(
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedTo,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listApplicationsForAdmin(
                driveId, studentId, companyId, status, branch, graduationYear, appliedFrom, appliedTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Applications fetched successfully", page));
    }

    @GetMapping("/admin/{applicationId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: view full application details")
    public ResponseEntity<ApiResponse<ApplicationResponse>> getApplicationForAdmin(
            @PathVariable Long applicationId
    ) {
        ApplicationResponse response = applicationService.getApplicationForAdmin(applicationId);
        return ResponseEntity.ok(ApiResponse.ok("Application details fetched successfully", response));
    }

    @PatchMapping("/admin/{applicationId}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: update an application's review status")
    public ResponseEntity<ApiResponse<ApplicationResponse>> updateApplicationStatusByAdmin(
            @PathVariable Long applicationId,
            @Valid @RequestBody UpdateApplicationStatusRequest request
    ) {
        ApplicationResponse updated = applicationService.updateApplicationStatusByAdmin(applicationId, request);
        return ResponseEntity.ok(ApiResponse.ok("Application status updated successfully", updated));
    }

    @GetMapping("/admin/drives/{driveId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: list applicants for a specific placement drive")
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listDriveApplicantsForAdmin(
            @PathVariable Long driveId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedTo,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listDriveApplicantsForAdmin(
                driveId, status, branch, graduationYear, appliedFrom, appliedTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Drive applicants fetched successfully", page));
    }

    // --- Company Endpoints ---

    @GetMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: list applications for the authenticated company's drives")
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listApplicationsForCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedTo,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listApplicationsForCompany(
                principal.getId(), driveId, status, branch, graduationYear, appliedFrom, appliedTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Company applications fetched successfully", page));
    }

    @GetMapping("/company/drives/{driveId}")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: list applicants for a specific drive owned by the company")
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listDriveApplicantsForCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long driveId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedTo,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listDriveApplicantsForCompany(
                principal.getId(), driveId, status, branch, graduationYear, appliedFrom, appliedTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Drive applicants fetched successfully", page));
    }

    @PatchMapping("/company/{applicationId}/status")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: update review status of an applicant on its own drive")
    public ResponseEntity<ApiResponse<ApplicationResponse>> updateApplicationStatusByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long applicationId,
            @Valid @RequestBody UpdateApplicationStatusRequest request
    ) {
        ApplicationResponse updated = applicationService.updateApplicationStatusByCompany(
                principal.getId(), applicationId, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Applicant status updated successfully", updated));
    }
}
