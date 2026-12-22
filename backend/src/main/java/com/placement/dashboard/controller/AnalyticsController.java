package com.placement.dashboard.controller;

import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.dashboard.dto.*;
import com.placement.dashboard.service.AnalyticsService;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * Administrative placement analytics endpoints supporting cohort, company, package,
 * monthly recruitment trend, and application breakdowns.
 */
@RestController
@RequestMapping("/api/v1/analytics")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Analytics", description = "Admin placement and recruitment analytics (branch-scoped for BRANCH_ADMIN)")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/placement")
    @Operation(summary = "Admin: fetch overall, branch-wise, and graduation-year placement rates (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Placement analytics fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter parameters"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<PlacementAnalyticsResponse>> getPlacementAnalytics(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        PlacementAnalyticsResponse response = analyticsService.getPlacementAnalytics(principal.getId(), filter);
        return ResponseEntity.ok(ApiResponse.ok("Placement analytics fetched successfully", response));
    }

    @GetMapping("/companies")
    @Operation(summary = "Admin: fetch paginated per-company recruitment funnel and conversion rates (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company analytics fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or pagination parameters"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<PagedResponse<CompanyAnalyticsResponse>>> getCompanyAnalytics(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo,
            @ParameterObject @PageableDefault(size = 20, sort = "companyName", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        PagedResponse<CompanyAnalyticsResponse> response = analyticsService.getCompanyAnalytics(
                principal.getId(), filter, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Company analytics fetched successfully", response));
    }

    @GetMapping("/packages")
    @Operation(summary = "Admin: fetch accepted-offer package statistics and CTC range distribution (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Package analytics fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter parameters"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<PackageAnalyticsResponse>> getPackageAnalytics(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        PackageAnalyticsResponse response = analyticsService.getPackageAnalytics(principal.getId(), filter);
        return ResponseEntity.ok(ApiResponse.ok("Package analytics fetched successfully", response));
    }

    @GetMapping("/recruitment-trends")
    @Operation(summary = "Admin: fetch monthly applications, completed interviews, offers, and placements (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Recruitment trends fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter parameters"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<RecruitmentTrendsResponse>> getRecruitmentTrends(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        RecruitmentTrendsResponse response = analyticsService.getRecruitmentTrends(principal.getId(), filter);
        return ResponseEntity.ok(ApiResponse.ok("Recruitment trends fetched successfully", response));
    }

    @GetMapping("/applications")
    @Operation(summary = "Admin: fetch application status counts with branch and company breakdowns (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Application analytics fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter parameters"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<ApplicationAnalyticsResponse>> getApplicationAnalytics(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        ApplicationAnalyticsResponse response = analyticsService.getApplicationAnalytics(principal.getId(), filter);
        return ResponseEntity.ok(ApiResponse.ok("Application analytics fetched successfully", response));
    }
}
