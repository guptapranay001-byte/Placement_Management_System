package com.placement.placement.controller;

import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.placement.dto.*;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.service.PlacementDriveService;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * REST endpoints for admin placement drive management and student open-drive discovery & eligibility.
 */
@RestController
@RequestMapping("/api/v1/drives")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Placement Drives", description = "Placement drive lifecycle management and student eligibility checks")
public class PlacementDriveController {

    private final PlacementDriveService driveService;

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(
            summary = "Admin: create a placement drive for a verified company",
            description = "Requires SUPER_ADMIN. Target company must be VERIFIED with an enabled user account, and eligibleBranches must use the eight official JECRC Foundation branch codes (CSE, IT, CSAI, ME, CE, EE, AIDS, ECE)."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Placement drive created"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid drive payload, compensation, dates, or branch code"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden — SUPER_ADMIN required or company account disabled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company not found")
    })
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> createDrive(
            @Valid @RequestBody PlacementDriveRequest request
    ) {
        PlacementDriveResponse created = driveService.createDrive(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Placement drive created successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(
            summary = "Admin: list placement drives with pagination and branch-scoped filters",
            description = "Accessible to SUPER_ADMIN (all branches) and BRANCH_ADMIN (read-only, automatically scoped to assigned DB branch). Passing another branch as BRANCH_ADMIN returns 403."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Placement drives fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Unsupported sort field or invalid filter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden — role or cross-branch filter denied")
    })
    public ResponseEntity<ApiResponse<PagedResponse<PlacementDriveSummaryResponse>>> listDrivesForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Filter by recruiting company ID") @RequestParam(required = false) Long companyId,
            @Parameter(description = "Filter by drive status") @RequestParam(required = false) DriveStatus status,
            @Parameter(description = "Filter by work mode") @RequestParam(required = false) WorkMode workMode,
            @Parameter(description = "Filter by employment type") @RequestParam(required = false) EmploymentType employmentType,
            @Parameter(description = "Filter by official branch code (SUPER_ADMIN only; BRANCH_ADMIN must omit or match assigned branch)") @RequestParam(required = false) String branch,
            @Parameter(description = "Filter by eligible graduation year") @RequestParam(required = false) Integer graduationYear,
            @Parameter(description = "Minimum CTC in LPA") @RequestParam(required = false) BigDecimal minCtcLpa,
            @Parameter(description = "Search by job title, location, or company name") @RequestParam(required = false) String search,
            @ParameterObject
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<PlacementDriveSummaryResponse> drives = driveService.listDrivesForAdmin(
                principal.getId(), companyId, status, workMode, employmentType, branch, graduationYear, minCtcLpa, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Placement drives fetched successfully", drives));
    }

    @GetMapping("/open")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(
            summary = "Student: list currently open placement drives eligible for the student's branch",
            description = "Returns OPEN drives within active application windows for VERIFIED and enabled companies matching the student's authoritative DB branch. Conflicting branch query params are rejected with 403."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Open placement drives fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Unsupported sort field"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden — invalid student branch or conflicting branch override"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<PlacementDriveSummaryResponse>>> listOpenDrives(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Filter by work mode") @RequestParam(required = false) WorkMode workMode,
            @Parameter(description = "Filter by employment type") @RequestParam(required = false) EmploymentType employmentType,
            @Parameter(description = "Optional branch verification parameter (must match student's authoritative branch)") @RequestParam(required = false) String branch,
            @Parameter(description = "Filter by eligible graduation year") @RequestParam(required = false) Integer graduationYear,
            @Parameter(description = "Search by job title, location, or company name") @RequestParam(required = false) String search,
            @ParameterObject
            @PageableDefault(size = 20, sort = "applicationClosingDate", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PagedResponse<PlacementDriveSummaryResponse> drives = driveService.listOpenDrivesForStudent(
                principal.getId(), workMode, employmentType, branch, graduationYear, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Open placement drives fetched successfully", drives));
    }

    @GetMapping("/open/{driveId}")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(
            summary = "Student: get full details of an open placement drive eligible for the student's branch",
            description = "Returns full PlacementDriveResponse only when the drive is OPEN within its active application window, the company is VERIFIED and enabled, and the student's authoritative DB branch is eligible."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Open placement drive details fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Drive closed, company ineligible, or outside student's branch"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Drive or student profile not found")
    })
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> getOpenDriveById(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Placement drive ID") @PathVariable Long driveId
    ) {
        PlacementDriveResponse drive = driveService.getOpenDriveByIdForStudent(principal.getId(), driveId);
        return ResponseEntity.ok(ApiResponse.ok("Open placement drive fetched successfully", drive));
    }

    @GetMapping("/{driveId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(
            summary = "Admin: get placement drive details by ID (branch-scoped for BRANCH_ADMIN)",
            description = "SUPER_ADMIN can view any drive. BRANCH_ADMIN can view only drives whose eligibleBranches include their assigned DB branch."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Placement drive fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden — outside BRANCH_ADMIN scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Placement drive not found")
    })
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> getDriveById(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Placement drive ID") @PathVariable Long driveId
    ) {
        PlacementDriveResponse drive = driveService.getDriveById(principal.getId(), driveId);
        return ResponseEntity.ok(ApiResponse.ok("Placement drive fetched successfully", drive));
    }

    @PutMapping("/{driveId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(
            summary = "Admin: update a placement drive",
            description = "SUPER_ADMIN only. Completed or cancelled drives cannot be updated."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Placement drive updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid payload, terminal drive status, or unsupported branch"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden — SUPER_ADMIN required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Drive or company not found")
    })
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> updateDrive(
            @Parameter(description = "Placement drive ID") @PathVariable Long driveId,
            @Valid @RequestBody PlacementDriveRequest request
    ) {
        PlacementDriveResponse updated = driveService.updateDrive(driveId, request);
        return ResponseEntity.ok(ApiResponse.ok("Placement drive updated successfully", updated));
    }

    @PatchMapping("/{driveId}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(
            summary = "Admin: change placement drive status",
            description = "SUPER_ADMIN only. Transitioning to OPEN requires a VERIFIED, enabled company and a future applicationClosingDate."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Placement drive status updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid status transition"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden — SUPER_ADMIN required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Placement drive not found")
    })
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> updateDriveStatus(
            @Parameter(description = "Placement drive ID") @PathVariable Long driveId,
            @Valid @RequestBody DriveStatusUpdateRequest request
    ) {
        PlacementDriveResponse updated = driveService.updateDriveStatus(driveId, request);
        return ResponseEntity.ok(ApiResponse.ok("Placement drive status updated successfully", updated));
    }

    @DeleteMapping("/{driveId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete a placement drive", description = "SUPER_ADMIN only.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Placement drive deleted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden — SUPER_ADMIN required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Placement drive not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteDrive(
            @Parameter(description = "Placement drive ID") @PathVariable Long driveId
    ) {
        driveService.deleteDrive(driveId);
        return ResponseEntity.ok(ApiResponse.ok("Placement drive deleted successfully", null));
    }

    @GetMapping("/{driveId}/eligibility")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(
            summary = "Student: evaluate eligibility for a placement drive",
            description = "Evaluates verification, placement status, application window, CGPA, active backlogs, authoritative branch, graduation year, and required skills. Rejects cross-branch and DRAFT/CANCELLED drives with 403."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Drive eligibility evaluated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Forbidden — cross-branch or unavailable drive"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Drive or student profile not found")
    })
    public ResponseEntity<ApiResponse<DriveEligibilityResponse>> checkEligibility(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Placement drive ID") @PathVariable Long driveId
    ) {
        DriveEligibilityResponse eligibility = driveService.checkEligibility(principal.getId(), driveId);
        return ResponseEntity.ok(ApiResponse.ok("Drive eligibility evaluated", eligibility));
    }
}
