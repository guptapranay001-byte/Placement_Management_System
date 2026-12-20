package com.placement.dashboard.controller;

import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.dashboard.dto.*;
import com.placement.dashboard.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Analytics", description = "Admin-only placement and recruitment analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/placement")
    @Operation(summary = "Admin: fetch overall, branch-wise, and graduation-year placement rates")
    public ResponseEntity<ApiResponse<PlacementAnalyticsResponse>> getPlacementAnalytics(
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        PlacementAnalyticsResponse response = analyticsService.getPlacementAnalytics(filter);
        return ResponseEntity.ok(ApiResponse.ok("Placement analytics fetched successfully", response));
    }

    @GetMapping("/companies")
    @Operation(summary = "Admin: fetch paginated per-company recruitment funnel and conversion rates")
    public ResponseEntity<ApiResponse<PagedResponse<CompanyAnalyticsResponse>>> getCompanyAnalytics(
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo,
            @PageableDefault(size = 20, sort = "companyName", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        PagedResponse<CompanyAnalyticsResponse> response = analyticsService.getCompanyAnalytics(filter, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Company analytics fetched successfully", response));
    }

    @GetMapping("/packages")
    @Operation(summary = "Admin: fetch accepted-offer package statistics and CTC range distribution")
    public ResponseEntity<ApiResponse<PackageAnalyticsResponse>> getPackageAnalytics(
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        PackageAnalyticsResponse response = analyticsService.getPackageAnalytics(filter);
        return ResponseEntity.ok(ApiResponse.ok("Package analytics fetched successfully", response));
    }

    @GetMapping("/recruitment-trends")
    @Operation(summary = "Admin: fetch monthly applications, completed interviews, offers, and placements")
    public ResponseEntity<ApiResponse<RecruitmentTrendsResponse>> getRecruitmentTrends(
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        RecruitmentTrendsResponse response = analyticsService.getRecruitmentTrends(filter);
        return ResponseEntity.ok(ApiResponse.ok("Recruitment trends fetched successfully", response));
    }

    @GetMapping("/applications")
    @Operation(summary = "Admin: fetch application status counts with branch and company breakdowns")
    public ResponseEntity<ApiResponse<ApplicationAnalyticsResponse>> getApplicationAnalytics(
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dateTo
    ) {
        AnalyticsFilter filter = new AnalyticsFilter(graduationYear, branch, companyId, driveId, dateFrom, dateTo);
        ApplicationAnalyticsResponse response = analyticsService.getApplicationAnalytics(filter);
        return ResponseEntity.ok(ApiResponse.ok("Application analytics fetched successfully", response));
    }
}
