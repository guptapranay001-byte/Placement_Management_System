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
 * REST endpoints for student drive applications, admin oversight, and company applicant workflows.
 */
@RestController
@RequestMapping("/api/v1/applications")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Applications", description = "Student drive applications, admin management, and company applicant review")
public class ApplicationController {

    private final ApplicationService applicationService;

    // --- Student Endpoints ---

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: apply to an open placement drive")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Application submitted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Student ineligible, drive closed, or validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile, placement drive, or resume not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Application already submitted for this drive")
    })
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
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Applications fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listMyApplications(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) Long driveId,
            @ParameterObject @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listMyApplications(
                principal.getId(), status, driveId, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Applications fetched successfully", page));
    }

    @GetMapping("/{applicationId}")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: view details of an owned application")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Application details fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Application not found")
    })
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
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Application withdrawn successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Application cannot be withdrawn in its current status"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Application not found")
    })
    public ResponseEntity<ApiResponse<ApplicationResponse>> withdrawMyApplication(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long applicationId
    ) {
        ApplicationResponse response = applicationService.withdrawMyApplication(principal.getId(), applicationId);
        return ResponseEntity.ok(ApiResponse.ok("Application withdrawn successfully", response));
    }

    // --- Admin Endpoints ---

    @GetMapping("/admin")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: view applications with filters and pagination (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Applications fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listApplicationsForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedTo,
            @RequestParam(required = false) String search,
            @ParameterObject @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listApplicationsForAdmin(
                principal.getId(), driveId, studentId, companyId, status, branch, graduationYear, appliedFrom, appliedTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Applications fetched successfully", page));
    }

    @GetMapping("/admin/{applicationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: view full application details (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Application details fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or application outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Application not found")
    })
    public ResponseEntity<ApiResponse<ApplicationResponse>> getApplicationForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long applicationId
    ) {
        ApplicationResponse response = applicationService.getApplicationForAdmin(principal.getId(), applicationId);
        return ResponseEntity.ok(ApiResponse.ok("Application details fetched successfully", response));
    }

    @PatchMapping("/admin/{applicationId}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: update an application's review status (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Application status updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid status transition or validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or application outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Application not found")
    })
    public ResponseEntity<ApiResponse<ApplicationResponse>> updateApplicationStatusByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long applicationId,
            @Valid @RequestBody UpdateApplicationStatusRequest request
    ) {
        ApplicationResponse updated = applicationService.updateApplicationStatusByAdmin(
                principal.getId(), applicationId, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Application status updated successfully", updated));
    }

    @GetMapping("/admin/drives/{driveId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: list applicants for a specific placement drive (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Drive applicants fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or drive/branch outside scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Placement drive not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listDriveApplicantsForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long driveId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedTo,
            @RequestParam(required = false) String search,
            @ParameterObject @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listDriveApplicantsForAdmin(
                principal.getId(), driveId, status, branch, graduationYear, appliedFrom, appliedTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Drive applicants fetched successfully", page));
    }

    // --- Company Endpoints ---

    @GetMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: list applications for the authenticated company's drives")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company applications fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listApplicationsForCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedTo,
            @RequestParam(required = false) String search,
            @ParameterObject @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listApplicationsForCompany(
                principal.getId(), driveId, status, branch, graduationYear, appliedFrom, appliedTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Company applications fetched successfully", page));
    }

    @GetMapping("/company/drives/{driveId}")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: list applicants for a specific drive owned by the company")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Drive applicants fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or drive not owned by company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile or placement drive not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationSummaryResponse>>> listDriveApplicantsForCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long driveId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime appliedTo,
            @RequestParam(required = false) String search,
            @ParameterObject @PageableDefault(size = 20, sort = "appliedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<ApplicationSummaryResponse> page = applicationService.listDriveApplicantsForCompany(
                principal.getId(), driveId, status, branch, graduationYear, appliedFrom, appliedTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Drive applicants fetched successfully", page));
    }

    @PatchMapping("/company/{applicationId}/status")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: update review status of an applicant on its own drive")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Applicant status updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid status transition or validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or application belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Application or company profile not found")
    })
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
