package com.placement.dashboard.service;

import com.placement.common.exception.BadRequestException;
import com.placement.common.response.PagedResponse;
import com.placement.dashboard.dto.*;
import com.placement.dashboard.repository.AnalyticsQueryRepository;
import com.placement.dashboard.repository.AnalyticsQueryRepository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock
    private AnalyticsQueryRepository analyticsQueryRepository;

    private AnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        analyticsService = new AnalyticsService(analyticsQueryRepository);
    }

    @Test
    void placementAnalytics_computesOverallBranchAndYearPercentages() {
        AnalyticsFilter filter = new AnalyticsFilter(2027, " cse ", null, null, null, null);
        when(analyticsQueryRepository.fetchStudentPlacementTotals(any()))
                .thenReturn(new StudentPlacementTotals(10, 8, 6, 2, 2));
        when(analyticsQueryRepository.fetchPlacementGroupedByBranch(any()))
                .thenReturn(List.of(new GroupedPlacementRow<>("CSE", 10, 8, 6, 2, 2)));
        when(analyticsQueryRepository.fetchPlacementGroupedByGraduationYear(any()))
                .thenReturn(List.of(new GroupedPlacementRow<>(2027, 10, 8, 6, 2, 2)));

        PlacementAnalyticsResponse res = analyticsService.getPlacementAnalytics(filter);

        assertThat(res.getOverallPlacementPercentage()).isEqualByComparingTo("75.00");
        assertThat(res.getOptedOutStudents()).isEqualTo(2L);
        assertThat(res.getBranchWisePlacement()).hasSize(1);
        assertThat(res.getBranchWisePlacement().getFirst().getPlacementPercentage()).isEqualByComparingTo("75.00");
        assertThat(res.getGraduationYearWisePlacement().getFirst().getGraduationYear()).isEqualTo(2027);
    }

    @Test
    void companyAnalytics_mergesApplicationAndOfferMetricsPerCompanyPage() {
        PageRequest pageable = PageRequest.of(0, 10);
        when(analyticsQueryRepository.fetchFilteredCompanyPage(any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(
                        new CompanyHeaderRow(1L, "Acme"),
                        new CompanyHeaderRow(2L, "Beta")
                ), pageable, 2));
        when(analyticsQueryRepository.fetchCompanyApplicationMetrics(eq(List.of(1L, 2L)), any()))
                .thenReturn(Map.of(1L, new CompanyApplicationAggregateRow(10L, 3L, 2L)));
        when(analyticsQueryRepository.fetchCompanyOfferMetrics(eq(List.of(1L, 2L)), any()))
                .thenReturn(Map.of(1L, new CompanyOfferAggregateRow(2L, 1L)));

        PagedResponse<CompanyAnalyticsResponse> page = analyticsService.getCompanyAnalytics(null, pageable);

        assertThat(page.getTotalElements()).isEqualTo(2L);
        assertThat(page.getContent().getFirst().getOffersAccepted()).isEqualTo(1L);
        assertThat(page.getContent().getFirst().getHiringConversionRate()).isEqualByComparingTo("10.00");
        assertThat(page.getContent().get(1).getApplicationsReceived()).isZero();
        assertThat(page.getContent().get(1).getHiringConversionRate()).isEqualByComparingTo("0.00");
    }

    @Test
    void packageAnalytics_computesMeanMedianAndBucketsWithEvenAndOddCounts() {
        // Even count: 4 students with max accepted CTC [4.50, 8.00, 12.00, 24.00]
        when(analyticsQueryRepository.fetchFilteredStudentMaxAcceptedPackages(any()))
                .thenReturn(List.of(
                        new BigDecimal("4.50"),
                        new BigDecimal("8.00"),
                        new BigDecimal("12.00"),
                        new BigDecimal("24.00")
                ));
        when(analyticsQueryRepository.countFilteredAcceptedOffers(any())).thenReturn(6L);

        PackageAnalyticsResponse res = analyticsService.getPackageAnalytics(null);

        assertThat(res.getPlacedStudentsWithPackageCount()).isEqualTo(4L);
        assertThat(res.getAcceptedOffersCount()).isEqualTo(6L);
        assertThat(res.getLowestCtcLpa()).isEqualByComparingTo("4.50");
        assertThat(res.getHighestCtcLpa()).isEqualByComparingTo("24.00");
        assertThat(res.getAverageCtcLpa()).isEqualByComparingTo("12.13");
        // Median of [4.50, 8.00, 12.00, 24.00] = (8 + 12) / 2 = 10.00
        assertThat(res.getMedianCtcLpa()).isEqualByComparingTo("10.00");
        assertThat(res.getCtcDistribution()).extracting(PackageAnalyticsResponse.CtcRangeBucket::getCount)
                .containsExactly(1L, 1L, 1L, 0L, 1L);
    }

    @Test
    void recruitmentTrends_mergesMonthlyMetricsChronologically() {
        when(analyticsQueryRepository.fetchMonthlyApplications(any()))
                .thenReturn(List.of(new MonthlyCountRow(2026, 11, 15, 0), new MonthlyCountRow(2026, 12, 8, 0)));
        when(analyticsQueryRepository.fetchMonthlyCompletedInterviews(any()))
                .thenReturn(List.of(new MonthlyCountRow(2026, 12, 5, 0)));
        when(analyticsQueryRepository.fetchMonthlyOffersIssued(any()))
                .thenReturn(List.of(new MonthlyCountRow(2026, 12, 3, 0)));
        when(analyticsQueryRepository.fetchMonthlyOffersAcceptedAndStudentsPlaced(any()))
                .thenReturn(List.of(new MonthlyCountRow(2026, 12, 3, 2)));

        RecruitmentTrendsResponse trends = analyticsService.getRecruitmentTrends(null);

        assertThat(trends.getMonthlyTrends()).hasSize(2);
        assertThat(trends.getMonthlyTrends().get(0).getYearMonth()).isEqualTo("2026-11");
        assertThat(trends.getMonthlyTrends().get(0).getApplicationsReceived()).isEqualTo(15);
        assertThat(trends.getMonthlyTrends().get(1).getYearMonth()).isEqualTo("2026-12");
        assertThat(trends.getMonthlyTrends().get(1).getInterviewsConducted()).isEqualTo(5);
        assertThat(trends.getMonthlyTrends().get(1).getOffersIssued()).isEqualTo(3);
        assertThat(trends.getMonthlyTrends().get(1).getOffersAccepted()).isEqualTo(3);
        assertThat(trends.getMonthlyTrends().get(1).getStudentsPlaced()).isEqualTo(2);
    }

    @Test
    void validatesInvalidAnalyticsFiltersCleanly() {
        LocalDateTime now = LocalDateTime.now();
        assertThatThrownBy(() -> analyticsService.getPlacementAnalytics(
                new AnalyticsFilter(1800, null, null, null, null, null)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> analyticsService.getPackageAnalytics(
                new AnalyticsFilter(null, null, -1L, null, null, null)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> analyticsService.getApplicationAnalytics(
                new AnalyticsFilter(null, null, null, 0L, null, null)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> analyticsService.getRecruitmentTrends(
                new AnalyticsFilter(null, null, null, null, now.plusDays(1), now)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("dateFrom");
    }
}
