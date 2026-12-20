package com.placement.dashboard.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Builder
public class PlacementAnalyticsResponse {

    private final long totalRegisteredStudents;
    private final long totalEligibleStudents;
    private final long placedStudents;
    private final long unplacedStudents;
    private final long optedOutStudents;
    private final BigDecimal overallPlacementPercentage;
    private final List<BranchPlacementStats> branchWisePlacement;
    private final List<GraduationYearPlacementStats> graduationYearWisePlacement;

    @Getter
    @Builder
    public static class BranchPlacementStats {
        private final String branch;
        private final long totalStudents;
        private final long eligibleStudents;
        private final long placedStudents;
        private final long unplacedStudents;
        private final long optedOutStudents;
        private final BigDecimal placementPercentage;
    }

    @Getter
    @Builder
    public static class GraduationYearPlacementStats {
        private final Integer graduationYear;
        private final long totalStudents;
        private final long eligibleStudents;
        private final long placedStudents;
        private final long unplacedStudents;
        private final long optedOutStudents;
        private final BigDecimal placementPercentage;
    }
}
