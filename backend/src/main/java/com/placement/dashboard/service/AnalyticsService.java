package com.placement.dashboard.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.common.exception.BadRequestException;
import com.placement.common.response.PagedResponse;
import com.placement.dashboard.dto.*;
import com.placement.dashboard.dto.PlacementAnalyticsResponse.BranchPlacementStats;
import com.placement.dashboard.dto.PlacementAnalyticsResponse.GraduationYearPlacementStats;
import com.placement.dashboard.dto.RecruitmentTrendsResponse.MonthlyRecruitmentTrend;
import com.placement.dashboard.repository.AnalyticsQueryRepository;
import com.placement.dashboard.repository.AnalyticsQueryRepository.*;
import com.placement.security.AdminScope;
import com.placement.security.BranchAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;

/**
 * Administrative placement, company, package, recruitment-trend, and application analytics workflows.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private static final int MIN_GRADUATION_YEAR = 1950;
    private static final int MAX_GRADUATION_YEAR = 2100;

    private final AnalyticsQueryRepository analyticsQueryRepository;
    private final BranchAccessService branchAccessService;

    @Transactional(readOnly = true)
    public PlacementAnalyticsResponse getPlacementAnalytics(Long actingUserId, AnalyticsFilter rawFilter) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        AnalyticsFilter filter = validateAndNormalizeFilter(scope, rawFilter);

        List<GroupedPlacementRow<String>> branchRows = analyticsQueryRepository.fetchPlacementGroupedByBranch(filter);
        long totalRegistered = 0L;
        long totalEligible = 0L;
        long placed = 0L;
        long unplaced = 0L;
        long optedOut = 0L;

        List<BranchPlacementStats> branchWise = new ArrayList<>(branchRows.size());
        for (GroupedPlacementRow<String> row : branchRows) {
            totalRegistered += row.totalStudents();
            totalEligible += row.eligibleStudents();
            placed += row.placedStudents();
            unplaced += row.unplacedStudents();
            optedOut += row.optedOutStudents();
            branchWise.add(BranchPlacementStats.builder()
                    .branch(row.groupKey())
                    .totalStudents(row.totalStudents())
                    .eligibleStudents(row.eligibleStudents())
                    .placedStudents(row.placedStudents())
                    .unplacedStudents(row.unplacedStudents())
                    .optedOutStudents(row.optedOutStudents())
                    .placementPercentage(
                            PackageSummaryCalculator.calculatePercentage(
                                    row.placedStudents(), row.eligibleStudents()
                            )
                    )
                    .build());
        }

        List<GraduationYearPlacementStats> yearWise = analyticsQueryRepository
                .fetchPlacementGroupedByGraduationYear(filter).stream()
                .map(row -> GraduationYearPlacementStats.builder()
                        .graduationYear(row.groupKey())
                        .totalStudents(row.totalStudents())
                        .eligibleStudents(row.eligibleStudents())
                        .placedStudents(row.placedStudents())
                        .unplacedStudents(row.unplacedStudents())
                        .optedOutStudents(row.optedOutStudents())
                        .placementPercentage(
                                PackageSummaryCalculator.calculatePercentage(
                                        row.placedStudents(), row.eligibleStudents()
                                )
                        )
                        .build())
                .toList();

        return PlacementAnalyticsResponse.builder()
                .totalRegisteredStudents(totalRegistered)
                .totalEligibleStudents(totalEligible)
                .placedStudents(placed)
                .unplacedStudents(unplaced)
                .optedOutStudents(optedOut)
                .overallPlacementPercentage(
                        PackageSummaryCalculator.calculatePercentage(placed, totalEligible)
                )
                .branchWisePlacement(branchWise)
                .graduationYearWisePlacement(yearWise)
                .build();
    }

    @Transactional(readOnly = true)
    public PagedResponse<CompanyAnalyticsResponse> getCompanyAnalytics(
            Long actingUserId,
            AnalyticsFilter rawFilter,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        AnalyticsFilter filter = validateAndNormalizeFilter(scope, rawFilter);
        Page<CompanyHeaderRow> companiesPage = analyticsQueryRepository.fetchFilteredCompanyPage(
                filter, pageable, scope.isBranchAdmin()
        );

        if (companiesPage.isEmpty()) {
            return PagedResponse.from(new PageImpl<>(List.of(), pageable, companiesPage.getTotalElements()));
        }

        List<Long> companyIds = companiesPage.getContent().stream()
                .map(CompanyHeaderRow::companyId)
                .toList();

        Map<Long, CompanyApplicationAggregateRow> appMetrics =
                analyticsQueryRepository.fetchCompanyApplicationMetrics(companyIds, filter);
        Map<Long, CompanyOfferAggregateRow> offerMetrics =
                analyticsQueryRepository.fetchCompanyOfferMetrics(companyIds, filter);

        List<CompanyAnalyticsResponse> items = companiesPage.getContent().stream()
                .map(company -> {
                    CompanyApplicationAggregateRow app = appMetrics.getOrDefault(
                            company.companyId(), new CompanyApplicationAggregateRow(0L, 0L, 0L)
                    );
                    CompanyOfferAggregateRow offer = offerMetrics.getOrDefault(
                            company.companyId(), new CompanyOfferAggregateRow(0L, 0L)
                    );
                    long conversionNumerator = app.cohortAcceptedOffers() >= 0
                            ? app.cohortAcceptedOffers()
                            : Math.min(offer.offersAccepted(), app.applicationsReceived());
                    return CompanyAnalyticsResponse.builder()
                            .companyId(company.companyId())
                            .companyName(company.companyName())
                            .applicationsReceived(app.applicationsReceived())
                            .shortlistedCandidates(app.shortlistedCandidates())
                            .selectedCandidates(app.selectedCandidates())
                            .offersIssued(offer.offersIssued())
                            .offersAccepted(offer.offersAccepted())
                            .hiringConversionRate(
                                    PackageSummaryCalculator.calculatePercentage(
                                            conversionNumerator, app.applicationsReceived()
                                    )
                            )
                            .build();
                })
                .toList();

        return PagedResponse.from(new PageImpl<>(items, pageable, companiesPage.getTotalElements()));
    }

    @Transactional(readOnly = true)
    public PackageAnalyticsResponse getPackageAnalytics(Long actingUserId, AnalyticsFilter rawFilter) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        AnalyticsFilter filter = validateAndNormalizeFilter(scope, rawFilter);
        List<StudentPackageAggregateRow> rows = analyticsQueryRepository.fetchFilteredStudentPackageAggregates(filter);
        List<BigDecimal> packagesAsc = new ArrayList<>(rows.size());
        long acceptedOffersCount = 0L;
        for (StudentPackageAggregateRow row : rows) {
            acceptedOffersCount += row.acceptedOffersCount();
            if (row.maxCtcLpa() != null) {
                packagesAsc.add(row.maxCtcLpa());
            }
        }
        packagesAsc.sort(Comparator.naturalOrder());
        PackageSummaryCalculator.PackageStats stats = PackageSummaryCalculator.summarizeAscending(packagesAsc);

        return PackageAnalyticsResponse.builder()
                .placedStudentsWithPackageCount(packagesAsc.size())
                .acceptedOffersCount(acceptedOffersCount)
                .highestCtcLpa(stats.highest())
                .lowestCtcLpa(stats.lowest())
                .averageCtcLpa(stats.average())
                .medianCtcLpa(stats.median())
                .ctcDistribution(stats.buckets())
                .build();
    }

    @Transactional(readOnly = true)
    public RecruitmentTrendsResponse getRecruitmentTrends(Long actingUserId, AnalyticsFilter rawFilter) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        AnalyticsFilter filter = validateAndNormalizeFilter(scope, rawFilter);
        Map<YearMonth, TrendAccumulator> byMonth = new TreeMap<>();

        for (MonthlyCountRow row : analyticsQueryRepository.fetchMonthlyApplications(filter)) {
            byMonth.computeIfAbsent(YearMonth.of(row.year(), row.month()), ym -> new TrendAccumulator())
                    .applicationsReceived = row.primaryCount();
        }
        for (MonthlyCountRow row : analyticsQueryRepository.fetchMonthlyCompletedInterviews(filter)) {
            byMonth.computeIfAbsent(YearMonth.of(row.year(), row.month()), ym -> new TrendAccumulator())
                    .interviewsConducted = row.primaryCount();
        }
        for (MonthlyCountRow row : analyticsQueryRepository.fetchMonthlyOffersIssued(filter)) {
            byMonth.computeIfAbsent(YearMonth.of(row.year(), row.month()), ym -> new TrendAccumulator())
                    .offersIssued = row.primaryCount();
        }
        for (MonthlyCountRow row : analyticsQueryRepository.fetchMonthlyOffersAcceptedAndStudentsPlaced(filter)) {
            TrendAccumulator acc = byMonth.computeIfAbsent(
                    YearMonth.of(row.year(), row.month()), ym -> new TrendAccumulator()
            );
            acc.offersAccepted = row.primaryCount();
            acc.studentsPlaced = row.secondaryCount();
        }

        List<MonthlyRecruitmentTrend> trends = byMonth.entrySet().stream()
                .map(entry -> {
                    YearMonth ym = entry.getKey();
                    TrendAccumulator acc = entry.getValue();
                    return MonthlyRecruitmentTrend.builder()
                            .year(ym.getYear())
                            .month(ym.getMonthValue())
                            .yearMonth(ym.toString())
                            .applicationsReceived(acc.applicationsReceived)
                            .interviewsConducted(acc.interviewsConducted)
                            .offersIssued(acc.offersIssued)
                            .offersAccepted(acc.offersAccepted)
                            .studentsPlaced(acc.studentsPlaced)
                            .build();
                })
                .toList();

        return RecruitmentTrendsResponse.builder()
                .monthlyTrends(trends)
                .build();
    }

    @Transactional(readOnly = true)
    public ApplicationAnalyticsResponse getApplicationAnalytics(Long actingUserId, AnalyticsFilter rawFilter) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        AnalyticsFilter filter = validateAndNormalizeFilter(scope, rawFilter);
        ApplicationTotals totals = analyticsQueryRepository.fetchFilteredApplicationTotals(filter);

        return ApplicationAnalyticsResponse.builder()
                .totalApplications(totals.totalApplications())
                .applied(totals.applied())
                .underReview(totals.underReview())
                .shortlisted(totals.shortlisted())
                .rejected(totals.rejected())
                .selected(totals.selected())
                .withdrawn(totals.withdrawn())
                .cancelled(totals.cancelled())
                .branchBreakdown(analyticsQueryRepository.fetchApplicationBreakdownByBranch(filter))
                .companyBreakdown(analyticsQueryRepository.fetchApplicationBreakdownByCompany(filter))
                .build();
    }

    private AnalyticsFilter validateAndNormalizeFilter(AdminScope scope, AnalyticsFilter raw) {
        String normalizedBranch = branchAccessService.resolveBranchFilter(scope, raw != null ? raw.branch() : null);
        if (raw == null) {
            return new AnalyticsFilter(null, normalizedBranch, null, null, null, null);
        }
        if (raw.graduationYear() != null
                && (raw.graduationYear() < MIN_GRADUATION_YEAR || raw.graduationYear() > MAX_GRADUATION_YEAR)) {
            throw new BadRequestException(
                    "graduationYear must be between " + MIN_GRADUATION_YEAR + " and " + MAX_GRADUATION_YEAR
            );
        }
        if (raw.companyId() != null && raw.companyId() <= 0) {
            throw new BadRequestException("companyId must be a positive ID");
        }
        if (raw.driveId() != null && raw.driveId() <= 0) {
            throw new BadRequestException("driveId must be a positive ID");
        }
        if (raw.dateFrom() != null && raw.dateTo() != null && raw.dateFrom().isAfter(raw.dateTo())) {
            throw new BadRequestException("dateFrom cannot be after dateTo");
        }
        return new AnalyticsFilter(
                raw.graduationYear(),
                normalizedBranch,
                raw.companyId(),
                raw.driveId(),
                raw.dateFrom(),
                raw.dateTo()
        );
    }

    private static final class TrendAccumulator {
        long applicationsReceived;
        long interviewsConducted;
        long offersIssued;
        long offersAccepted;
        long studentsPlaced;
    }
}
