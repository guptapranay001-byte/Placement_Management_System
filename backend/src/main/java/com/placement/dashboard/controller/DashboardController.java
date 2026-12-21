package com.placement.dashboard.controller;

import com.placement.common.response.ApiResponse;
import com.placement.dashboard.dto.AdminDashboardResponse;
import com.placement.dashboard.dto.BranchAdminDashboardResponse;
import com.placement.dashboard.dto.CompanyDashboardResponse;
import com.placement.dashboard.dto.StudentDashboardResponse;
import com.placement.dashboard.service.DashboardService;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Role-scoped summary dashboards for SUPER_ADMIN, BRANCH_ADMIN, STUDENT, and COMPANY users.
 */
@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboards", description = "Role-specific KPIs and activity summaries")
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/admin")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Super Admin: fetch system-wide placement, drive, application, interview, and offer KPIs")
    public ResponseEntity<ApiResponse<AdminDashboardResponse>> getAdminDashboard() {
        AdminDashboardResponse response = dashboardService.getAdminDashboard();
        return ResponseEntity.ok(ApiResponse.ok("Admin dashboard fetched successfully", response));
    }

    @GetMapping("/branch-admin")
    @PreAuthorize("hasRole('BRANCH_ADMIN')")
    @Operation(summary = "Branch Admin: fetch database-scoped student, placement, and eligible drive KPIs")
    public ResponseEntity<ApiResponse<BranchAdminDashboardResponse>> getBranchAdminDashboard(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        BranchAdminDashboardResponse response = dashboardService.getBranchAdminDashboard(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Branch admin dashboard fetched successfully", response));
    }

    @GetMapping("/student")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: fetch personal placement progress, eligible open drives, and recent activity")
    public ResponseEntity<ApiResponse<StudentDashboardResponse>> getStudentDashboard(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        StudentDashboardResponse response = dashboardService.getStudentDashboard(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Student dashboard fetched successfully", response));
    }

    @GetMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: fetch own company recruitment funnel and hiring metrics")
    public ResponseEntity<ApiResponse<CompanyDashboardResponse>> getCompanyDashboard(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        CompanyDashboardResponse response = dashboardService.getCompanyDashboard(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Company dashboard fetched successfully", response));
    }
}
