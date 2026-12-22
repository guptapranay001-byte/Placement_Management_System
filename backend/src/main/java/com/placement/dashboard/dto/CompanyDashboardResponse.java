package com.placement.dashboard.dto;

import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class CompanyDashboardResponse {

    private final CompanyInfo companyInfo;
    private final DriveStats placementDrives;
    private final ApplicationStats applications;
    private final InterviewStats interviews;
    private final OfferStats offers;
    private final HiringMetrics hiringMetrics;

    @Getter
    @Builder
    public static class CompanyInfo {
        private final Long companyId;
        private final String companyName;
        private final CompanyVerificationStatus verificationStatus;
        private final String industry;
        private final String location;
        private final CompanySize companySize;
        private final String website;
        private final String description;
        private final String contactEmail;
        private final String contactNumber;
        private final String logoUrl;
        private final String verificationRemarks;
        private final String recruiterName;
        private final String recruiterDesignation;
        private final String recruiterEmail;
        private final String recruiterPhone;
    }

    @Getter
    @Builder
    public static class DriveStats {
        private final long totalDrivesCreated;
        private final long openDrives;
        private final long draftDrives;
        private final long closedDrives;
        private final long completedDrives;
        private final long cancelledDrives;
    }

    @Getter
    @Builder
    public static class ApplicationStats {
        private final long totalApplicationsReceived;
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
    public static class InterviewStats {
        private final long totalInterviews;
        private final long upcomingInterviews;
        private final long overdueInterviews;
        private final long completedInterviews;
        private final long cancelledInterviews;
        private final long noShowInterviews;
    }

    @Getter
    @Builder
    public static class OfferStats {
        private final long totalOffers;
        private final long totalOffersIssued;
        private final long draft;
        private final long pending;
        private final long accepted;
        private final long rejected;
        private final long expired;
        private final long withdrawn;
    }

    @Getter
    @Builder
    public static class HiringMetrics {
        private final long totalSelectedCandidates;
        private final long totalAcceptedOffers;
        private final BigDecimal offerAcceptanceRate;
        private final BigDecimal hiringConversionRate;
    }
}
