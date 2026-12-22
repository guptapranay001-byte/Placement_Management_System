package com.placement.dashboard.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class AdminDashboardResponse {

    private final StudentStatistics studentStatistics;
    private final CompanyStatistics companyStatistics;
    private final PlacementDriveStatistics driveStatistics;
    private final ApplicationStatistics applicationStatistics;
    private final InterviewStatistics interviewStatistics;
    private final OfferStatistics offerStatistics;
    private final PlacementStatistics placementStatistics;

    @Getter
    @Builder
    public static class StudentStatistics {
        private final long totalRegisteredStudents;
        private final long verifiedStudents;
        private final long pendingVerificationStudents;
        private final long rejectedStudents;
        private final long placedStudents;
        private final long unplacedStudents;
        private final long optedOutStudents;
    }

    @Getter
    @Builder
    public static class CompanyStatistics {
        private final long totalCompanies;
        private final long verifiedCompanies;
        private final long pendingVerificationCompanies;
        private final long rejectedCompanies;
    }

    @Getter
    @Builder
    public static class PlacementDriveStatistics {
        private final long totalDrives;
        private final long openDrives;
        private final long draftDrives;
        private final long closedDrives;
        private final long completedDrives;
        private final long cancelledDrives;
    }

    @Getter
    @Builder
    public static class ApplicationStatistics {
        private final long totalApplications;
        private final long applied;
        private final long underReview;
        private final long shortlisted;
        private final long rejected;
        private final long selected;
        private final long withdrawn;
        private final long cancelled;
    }

    @Getter
    @Builder
    public static class InterviewStatistics {
        private final long totalInterviews;
        private final long scheduled;
        private final long rescheduled;
        private final long completed;
        private final long cancelled;
        private final long noShow;
    }

    @Getter
    @Builder
    public static class OfferStatistics {
        private final long totalOffers;
        private final long draft;
        private final long pending;
        private final long accepted;
        private final long rejected;
        private final long expired;
        private final long withdrawn;
    }

    @Getter
    @Builder
    public static class PlacementStatistics {
        private final long totalEligibleStudents;
        private final long totalPlacedStudents;
        private final BigDecimal placementPercentage;
        private final BigDecimal averagePackage;
        private final BigDecimal highestPackage;
        private final BigDecimal lowestPackage;
        private final long acceptedOffersCount;
    }
}
