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
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
@Tag(name = "Placement Drives", description = "Placement drive lifecycle management and student eligibility checks")
public class PlacementDriveController {

    private final PlacementDriveService driveService;

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: create a placement drive for a verified company")
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> createDrive(
            @Valid @RequestBody PlacementDriveRequest request
    ) {
        PlacementDriveResponse created = driveService.createDrive(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Placement drive created successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: list all placement drives with pagination and filters")
    public ResponseEntity<ApiResponse<PagedResponse<PlacementDriveSummaryResponse>>> listDrivesForAdmin(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) DriveStatus status,
            @RequestParam(required = false) WorkMode workMode,
            @RequestParam(required = false) EmploymentType employmentType,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) BigDecimal minCtcLpa,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<PlacementDriveSummaryResponse> drives = driveService.listDrivesForAdmin(
                companyId, status, workMode, employmentType, branch, graduationYear, minCtcLpa, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Placement drives fetched successfully", drives));
    }

    @GetMapping("/open")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: list currently open placement drives")
    public ResponseEntity<ApiResponse<PagedResponse<PlacementDriveSummaryResponse>>> listOpenDrives(
            @RequestParam(required = false) WorkMode workMode,
            @RequestParam(required = false) EmploymentType employmentType,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "applicationClosingDate", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PagedResponse<PlacementDriveSummaryResponse> drives = driveService.listOpenDrivesForStudent(
                workMode, employmentType, branch, graduationYear, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Open placement drives fetched successfully", drives));
    }

    @GetMapping("/{driveId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: get placement drive details by ID")
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> getDriveById(@PathVariable Long driveId) {
        PlacementDriveResponse drive = driveService.getDriveById(driveId);
        return ResponseEntity.ok(ApiResponse.ok("Placement drive fetched successfully", drive));
    }

    @PutMapping("/{driveId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: update a placement drive")
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> updateDrive(
            @PathVariable Long driveId,
            @Valid @RequestBody PlacementDriveRequest request
    ) {
        PlacementDriveResponse updated = driveService.updateDrive(driveId, request);
        return ResponseEntity.ok(ApiResponse.ok("Placement drive updated successfully", updated));
    }

    @PatchMapping("/{driveId}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: change placement drive status")
    public ResponseEntity<ApiResponse<PlacementDriveResponse>> updateDriveStatus(
            @PathVariable Long driveId,
            @Valid @RequestBody DriveStatusUpdateRequest request
    ) {
        PlacementDriveResponse updated = driveService.updateDriveStatus(driveId, request);
        return ResponseEntity.ok(ApiResponse.ok("Placement drive status updated successfully", updated));
    }

    @DeleteMapping("/{driveId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete a placement drive")
    public ResponseEntity<ApiResponse<Void>> deleteDrive(@PathVariable Long driveId) {
        driveService.deleteDrive(driveId);
        return ResponseEntity.ok(ApiResponse.ok("Placement drive deleted successfully", null));
    }

    @GetMapping("/{driveId}/eligibility")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: evaluate eligibility for a placement drive")
    public ResponseEntity<ApiResponse<DriveEligibilityResponse>> checkEligibility(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long driveId
    ) {
        DriveEligibilityResponse eligibility = driveService.checkEligibility(principal.getId(), driveId);
        return ResponseEntity.ok(ApiResponse.ok("Drive eligibility evaluated", eligibility));
    }
}
