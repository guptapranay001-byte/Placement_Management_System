package com.placement.dashboard.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.placement.application.entity.ApplicationStatus;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.notification.entity.NotificationType;
import com.placement.offer.entity.OfferStatus;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.VerificationStatus;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class StudentDashboardResponse {

    private final ProfileOverview profile;
    private final ApplicationOverview applications;
    private final InterviewOverview interviews;
    private final OfferOverview offers;
    private final DriveOverview placementDrives;
    private final List<RecentApplicationItem> recentApplications;
    private final List<UpcomingInterviewItem> upcomingInterviews;
    private final List<RecentNotificationItem> recentNotifications;
    private final List<RecentOfferItem> recentOffers;

    @Getter
    @Builder
    public static class ProfileOverview {
        private final Long studentId;
        private final int profileCompletionPercentage;
        private final VerificationStatus verificationStatus;
        private final PlacementStatus placementStatus;
    }

    @Getter
    @Builder
    public static class ApplicationOverview {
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
    public static class InterviewOverview {
        private final long totalInterviews;
        private final long upcomingInterviews;
        private final long overdueInterviews;
        private final long completedInterviews;
        private final long cancelledInterviews;
        private final long noShowInterviews;
    }

    @Getter
    @Builder
    public static class OfferOverview {
        private final long totalReceivedOffers;
        private final long pendingOffers;
        private final long acceptedOffers;
        private final long rejectedOffers;
        private final long expiredOffers;
        private final long withdrawnOffers;
    }

    @Getter
    @Builder
    public static class DriveOverview {
        private final long totalCurrentlyOpenDrives;
        private final long totalEligibleDrives;
    }

    @Getter
    @Builder
    public static class RecentApplicationItem {
        private final Long applicationId;
        private final Long driveId;
        private final String companyName;
        private final String jobTitle;
        private final ApplicationStatus status;
        private final LocalDateTime appliedAt;
    }

    @Getter
    @Builder
    public static class UpcomingInterviewItem {
        private final Long interviewId;
        private final Long applicationId;
        private final String companyName;
        private final String jobTitle;
        private final String roundName;
        private final Integer roundNumber;
        private final InterviewType interviewType;
        private final InterviewMode interviewMode;
        private final LocalDateTime scheduledAt;
        private final Integer durationMinutes;
        private final String meetingLink;
        private final String interviewLocation;
        private final InterviewStatus status;
    }

    @Getter
    @Builder
    public static class RecentNotificationItem {
        private final Long notificationId;
        private final String title;
        private final String message;
        private final NotificationType notificationType;
        private final String actionUrl;

        @JsonProperty("isRead")
        private final boolean isRead;

        private final LocalDateTime createdAt;
    }

    @Getter
    @Builder
    public static class RecentOfferItem {
        private final Long offerId;
        private final Long applicationId;
        private final String companyName;
        private final String jobTitle;
        private final BigDecimal ctcLpa;
        private final OfferStatus status;
        private final LocalDateTime offerReleaseDate;
        private final LocalDateTime offerExpiryDate;
        private final LocalDate expectedJoiningDate;
    }
}
