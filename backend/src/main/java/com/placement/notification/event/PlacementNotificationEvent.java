package com.placement.notification.event;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.company.entity.Company;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewFeedback;
import com.placement.notification.entity.NotificationType;
import com.placement.offer.entity.Offer;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.service.DriveEligibilityCalculator;
import lombok.Getter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable domain event carrying safe notification payloads across Placement Drive, Application,
 * Interview, and Offer lifecycle transitions so persistence and email delivery execute strictly after commit.
 */
@Getter
public class PlacementNotificationEvent {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private final List<NotificationDeliveryItem> items;
    private final NotificationDeliveryItem adminTemplate;
    private final Set<DepartmentBranch> adminBranches;

    private PlacementNotificationEvent(
            List<NotificationDeliveryItem> items,
            NotificationDeliveryItem adminTemplate
    ) {
        this(items, adminTemplate, Set.of());
    }

    private PlacementNotificationEvent(
            List<NotificationDeliveryItem> items,
            NotificationDeliveryItem adminTemplate,
            Set<DepartmentBranch> adminBranches
    ) {
        this.items = items == null ? List.of() : List.copyOf(items);
        this.adminTemplate = adminTemplate;
        this.adminBranches = adminBranches == null ? Set.of() : Set.copyOf(adminBranches);
    }

    public static PlacementNotificationEvent driveOpened(
            PlacementDrive drive,
            Collection<User> eligibleStudentUsers
    ) {
        Long driveId = drive.getId();
        Company company = drive.getCompany();
        User companyUser = company != null ? company.getUser() : null;
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        Set<DepartmentBranch> eligibleBranches = resolveDriveBranches(drive);
        String eventKey = "DRIVE:" + driveId + ":OPENED";
        String studentActionUrl = driveId != null ? "/student/drives/" + driveId : "/student/drives";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                companyUser,
                NotificationType.PLACEMENT_ANNOUNCEMENT,
                "Placement Drive Opened",
                "Your placement drive for " + jobTitle + " is now open for applications.",
                "DRIVE",
                driveId,
                "/company/dashboard",
                eventKey
        );

        if (eligibleStudentUsers != null) {
            Set<Long> addedStudentIds = new LinkedHashSet<>();
            for (User studentUser : eligibleStudentUsers) {
                if (studentUser == null || studentUser.getId() == null || !addedStudentIds.add(studentUser.getId())) {
                    continue;
                }
                addRecipientItem(
                        items,
                        studentUser,
                        NotificationType.PLACEMENT_ANNOUNCEMENT,
                        "New Placement Drive Open",
                        companyName + " is hiring for " + jobTitle + ". Review eligibility and apply before the deadline.",
                        "DRIVE",
                        driveId,
                        studentActionUrl,
                        eventKey
                );
            }
        }

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.PLACEMENT_ANNOUNCEMENT,
                "Placement Drive Opened",
                companyName + " opened a placement drive for " + jobTitle + ".",
                "DRIVE",
                driveId,
                "/admin/drives",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, eligibleBranches);
    }

    public static PlacementNotificationEvent driveClosed(PlacementDrive drive) {
        Long driveId = drive.getId();
        Company company = drive.getCompany();
        User companyUser = company != null ? company.getUser() : null;
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        Set<DepartmentBranch> eligibleBranches = resolveDriveBranches(drive);
        String eventKey = "DRIVE:" + driveId + ":CLOSED";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                companyUser,
                NotificationType.SYSTEM_NOTIFICATION,
                "Placement Drive Closed",
                "Your placement drive for " + jobTitle + " has been closed to new applications.",
                "DRIVE",
                driveId,
                "/company/dashboard",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.SYSTEM_NOTIFICATION,
                "Placement Drive Closed",
                companyName + "'s placement drive for " + jobTitle + " has closed.",
                "DRIVE",
                driveId,
                "/admin/drives",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, eligibleBranches);
    }

    public static PlacementNotificationEvent driveCancelled(PlacementDrive drive) {
        Long driveId = drive.getId();
        Company company = drive.getCompany();
        User companyUser = company != null ? company.getUser() : null;
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        Set<DepartmentBranch> eligibleBranches = resolveDriveBranches(drive);
        String eventKey = "DRIVE:" + driveId + ":CANCELLED";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                companyUser,
                NotificationType.SYSTEM_NOTIFICATION,
                "Placement Drive Cancelled",
                "Your placement drive for " + jobTitle + " has been cancelled.",
                "DRIVE",
                driveId,
                "/company/dashboard",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.SYSTEM_NOTIFICATION,
                "Placement Drive Cancelled",
                companyName + "'s placement drive for " + jobTitle + " has been cancelled.",
                "DRIVE",
                driveId,
                "/admin/drives",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, eligibleBranches);
    }

    public static PlacementNotificationEvent applicationSubmitted(Application application) {
        Long appId = application.getId();
        PlacementDrive drive = application.getDrive();
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Student");
        Long driveId = drive != null ? drive.getId() : null;
        String eventKey = "APP:" + appId + ":SUBMITTED";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.APPLICATION_SUBMITTED,
                "Application Submitted",
                "Your application for " + jobTitle + " at " + companyName + " has been submitted.",
                "APPLICATION",
                appId,
                "/student/applications",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.APPLICATION_SUBMITTED,
                "New Application Received",
                studentName + " applied for " + jobTitle + ".",
                "APPLICATION",
                appId,
                companyApplicantsUrl(driveId),
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.APPLICATION_SUBMITTED,
                "New Placement Application",
                studentName + " applied for " + jobTitle + " at " + companyName + ".",
                "APPLICATION",
                appId,
                "/admin/applications",
                eventKey
        );
        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent applicationStatusChanged(
            Application application,
            ApplicationStatus newStatus
    ) {
        NotificationType type = switch (newStatus) {
            case UNDER_REVIEW -> NotificationType.APPLICATION_UNDER_REVIEW;
            case SHORTLISTED -> NotificationType.APPLICATION_SHORTLISTED;
            case REJECTED -> NotificationType.APPLICATION_REJECTED;
            case SELECTED -> NotificationType.APPLICATION_SELECTED;
            case WITHDRAWN -> NotificationType.APPLICATION_WITHDRAWN;
            case CANCELLED -> NotificationType.SYSTEM_NOTIFICATION;
            case APPLIED -> NotificationType.APPLICATION_SUBMITTED;
        };

        Long appId = application.getId();
        PlacementDrive drive = application.getDrive();
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long driveId = drive != null ? drive.getId() : null;
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Student");
        String eventKey = "APP:" + appId + ":STATUS:" + newStatus.name();

        String title;
        String studentMessage;
        String companyTitle = null;
        String companyMessage = null;
        String adminTitle = null;
        String adminMessage = null;
        switch (newStatus) {
            case UNDER_REVIEW -> {
                title = "Application Under Review";
                studentMessage = "Your application for " + jobTitle + " at " + companyName + " is now under review.";
            }
            case SHORTLISTED -> {
                title = "Application Shortlisted";
                studentMessage = "Good news! You have been shortlisted for " + jobTitle + " at " + companyName + ".";
                companyTitle = "Application Shortlisted";
                companyMessage = studentName + " was shortlisted for " + jobTitle + ".";
                adminTitle = "Candidate Shortlisted";
                adminMessage = studentName + " was shortlisted for " + jobTitle + " at " + companyName + ".";
            }
            case SELECTED -> {
                title = "Application Selected";
                studentMessage = "Congratulations! You have been selected for " + jobTitle + " at " + companyName + ".";
                companyTitle = "Candidate Selected";
                companyMessage = studentName + " was selected for " + jobTitle + ".";
                adminTitle = "Candidate Selected";
                adminMessage = studentName + " was selected for " + jobTitle + " at " + companyName + ".";
            }
            case REJECTED -> {
                title = "Application Status Update";
                studentMessage = "Your application for " + jobTitle + " at " + companyName + " was not moved forward.";
                companyTitle = "Application Rejected";
                companyMessage = studentName + "'s application for " + jobTitle + " was marked rejected.";
                adminTitle = "Application Rejected";
                adminMessage = studentName + "'s application for " + jobTitle + " at " + companyName + " was marked rejected.";
            }
            case WITHDRAWN -> {
                title = "Application Withdrawn";
                studentMessage = "Your application for " + jobTitle + " at " + companyName + " has been withdrawn.";
                companyTitle = "Application Withdrawn";
                companyMessage = studentName + " withdrew their application for " + jobTitle + ".";
                adminTitle = "Application Withdrawn";
                adminMessage = studentName + " withdrew their application for " + jobTitle + " at " + companyName + ".";
            }
            case CANCELLED -> {
                title = "Application Cancelled";
                studentMessage = "Your application for " + jobTitle + " at " + companyName
                        + " was cancelled because the placement drive was cancelled.";
                companyTitle = "Application Cancelled";
                companyMessage = studentName + "'s application for " + jobTitle
                        + " was cancelled because the placement drive was cancelled.";
                adminTitle = "Application Cancelled";
                adminMessage = studentName + "'s application for " + jobTitle + " at " + companyName
                        + " was cancelled due to drive cancellation.";
            }
            default -> {
                title = "Application Status Update";
                studentMessage = "Your application status for " + jobTitle + " at " + companyName + " was updated to " + newStatus.name() + ".";
            }
        }

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                type,
                title,
                studentMessage,
                "APPLICATION",
                appId,
                "/student/applications",
                eventKey
        );
        if (companyTitle != null && companyMessage != null) {
            addRecipientItem(
                    items,
                    companyUser,
                    type,
                    companyTitle,
                    companyMessage,
                    "APPLICATION",
                    appId,
                    companyApplicantsUrl(driveId),
                    eventKey
            );
        }

        NotificationDeliveryItem adminTemplate = (adminTitle != null && adminMessage != null)
                ? new NotificationDeliveryItem(
                null,
                null,
                null,
                type,
                adminTitle,
                adminMessage,
                "APPLICATION",
                appId,
                "/admin/applications",
                eventKey
        )
                : null;

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent applicationWithdrawn(Application application) {
        Long appId = application.getId();
        PlacementDrive drive = application.getDrive();
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Student");
        Long driveId = drive != null ? drive.getId() : null;
        String eventKey = "APP:" + appId + ":WITHDRAWN";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.APPLICATION_WITHDRAWN,
                "Application Withdrawn",
                "You withdrew your application for " + jobTitle + " at " + companyName + ".",
                "APPLICATION",
                appId,
                "/student/applications",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.APPLICATION_WITHDRAWN,
                "Application Withdrawn",
                studentName + " withdrew their application for " + jobTitle + ".",
                "APPLICATION",
                appId,
                companyApplicantsUrl(driveId),
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.APPLICATION_WITHDRAWN,
                "Application Withdrawn",
                studentName + " withdrew their application for " + jobTitle + " at " + companyName + ".",
                "APPLICATION",
                appId,
                "/admin/applications",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent interviewScheduled(Interview interview) {
        return buildInterviewEvent(
                interview,
                NotificationType.INTERVIEW_SCHEDULED,
                "Interview Scheduled",
                "INT:" + interview.getId() + ":SCHEDULED"
        );
    }

    public static PlacementNotificationEvent interviewRescheduled(Interview interview) {
        String fingerprint = shortHash(
                Objects.toString(interview.getScheduledAt(), ""),
                Objects.toString(interview.getDurationMinutes(), ""),
                Objects.toString(interview.getInterviewMode(), ""),
                Objects.toString(interview.getMeetingLink(), ""),
                Objects.toString(interview.getInterviewLocation(), ""),
                Objects.toString(interview.getRoundNumber(), "")
        );
        return buildInterviewEvent(
                interview,
                NotificationType.INTERVIEW_RESCHEDULED,
                "Interview Rescheduled",
                "INT:" + interview.getId() + ":RESCHEDULED:" + fingerprint
        );
    }

    public static PlacementNotificationEvent interviewCancelled(Interview interview) {
        Application application = interview.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long interviewId = interview.getId();
        String roundName = safeRoundName(interview);
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String eventKey = "INT:" + interviewId + ":CANCELLED";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.INTERVIEW_CANCELLED,
                "Interview Cancelled",
                "Your " + roundName + " interview for " + jobTitle + " at " + companyName + " has been cancelled.",
                "INTERVIEW",
                interviewId,
                "/student/interviews",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.INTERVIEW_CANCELLED,
                "Interview Cancelled",
                roundName + " interview for " + studentName + " (" + jobTitle + ") has been cancelled.",
                "INTERVIEW",
                interviewId,
                "/company/interviews",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.INTERVIEW_CANCELLED,
                "Interview Cancelled",
                roundName + " interview for " + studentName + " at " + companyName + " was cancelled.",
                "INTERVIEW",
                interviewId,
                "/admin/interviews",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent interviewCompleted(Interview interview) {
        Application application = interview.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long interviewId = interview.getId();
        String roundName = safeRoundName(interview);
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String eventKey = "INT:" + interviewId + ":COMPLETED";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.INTERVIEW_COMPLETED,
                "Interview Completed",
                "Your " + roundName + " interview for " + jobTitle + " at " + companyName + " has been marked completed.",
                "INTERVIEW",
                interviewId,
                "/student/interviews",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.INTERVIEW_COMPLETED,
                "Interview Completed",
                roundName + " interview for " + studentName + " (" + jobTitle + ") is marked completed.",
                "INTERVIEW",
                interviewId,
                "/company/interviews",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.INTERVIEW_COMPLETED,
                "Interview Completed",
                roundName + " interview for " + studentName + " at " + companyName + " was completed.",
                "INTERVIEW",
                interviewId,
                "/admin/interviews",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent interviewNoShow(Interview interview) {
        Application application = interview.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long interviewId = interview.getId();
        String roundName = safeRoundName(interview);
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String eventKey = "INT:" + interviewId + ":NO_SHOW";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.SYSTEM_NOTIFICATION,
                "Interview Status Updated",
                "Your " + roundName + " interview for " + jobTitle + " at " + companyName
                        + " was marked as no-show. Please contact the placement office if needed.",
                "INTERVIEW",
                interviewId,
                "/student/interviews",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.SYSTEM_NOTIFICATION,
                "Candidate Marked No-Show",
                studentName + " was marked as no-show for the " + roundName + " interview (" + jobTitle + ").",
                "INTERVIEW",
                interviewId,
                "/company/interviews",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.SYSTEM_NOTIFICATION,
                "Candidate Marked No-Show",
                studentName + " was marked as no-show for the " + roundName + " interview at " + companyName
                        + " (" + jobTitle + ").",
                "INTERVIEW",
                interviewId,
                "/admin/interviews",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent interviewOutcomeUpdated(Interview interview) {
        Application application = interview.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long interviewId = interview.getId();
        String roundName = safeRoundName(interview);
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        InterviewFeedback feedback = interview.getFeedback();
        // Hash content fields only so identical retries remain idempotent without exposing confidential feedback data.
        String normalizedScore = feedback != null && feedback.getOverallScore() != null
                ? feedback.getOverallScore().stripTrailingZeros().toPlainString()
                : "";
        String fingerprint = feedback == null ? "EMPTY" : shortHash(
                Objects.toString(feedback.getRecommendation(), ""),
                normalizedScore,
                Objects.toString(feedback.getTechnicalRating(), ""),
                Objects.toString(feedback.getCommunicationRating(), ""),
                Objects.toString(feedback.getProblemSolvingRating(), ""),
                normalizeFeedbackText(feedback.getStrengths()),
                normalizeFeedbackText(feedback.getAreasOfImprovement()),
                normalizeFeedbackText(feedback.getInterviewRemarks())
        );
        String eventKey = "INT:" + interviewId + ":OUTCOME:" + fingerprint;

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.SYSTEM_NOTIFICATION,
                "Interview Outcome Updated",
                "The evaluation for your " + roundName + " interview for " + jobTitle + " at " + companyName
                        + " has been recorded.",
                "INTERVIEW",
                interviewId,
                "/student/interviews",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.SYSTEM_NOTIFICATION,
                "Interview Feedback Recorded",
                "Evaluation feedback has been recorded for " + studentName + "'s " + roundName
                        + " interview (" + jobTitle + ").",
                "INTERVIEW",
                interviewId,
                "/company/interviews",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.SYSTEM_NOTIFICATION,
                "Interview Outcome Updated",
                "Evaluation feedback was recorded for " + studentName + "'s " + roundName
                        + " interview at " + companyName + " (" + jobTitle + ").",
                "INTERVIEW",
                interviewId,
                "/admin/interviews",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent offerReleased(Offer offer) {
        Application application = offer.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long offerId = offer.getId();
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String jobTitle = offer.getJobTitle() != null ? offer.getJobTitle() : safeJobTitle(drive);
        String eventKey = "OFFER:" + offerId + ":RELEASED";
        String expiryText = offer.getOfferExpiryDate() != null
                ? offer.getOfferExpiryDate().format(DATE_TIME_FORMATTER)
                : "the offer deadline";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.OFFER_RELEASED,
                "New Offer Released",
                companyName + " has released an offer for " + jobTitle + " (CTC: " + offer.getCtcLpa() + " LPA). Respond before " + expiryText + ".",
                "OFFER",
                offerId,
                "/student/offers",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.OFFER_RELEASED,
                "Offer Released",
                "Offer for " + jobTitle + " to " + studentName + " has been released.",
                "OFFER",
                offerId,
                "/company/offers",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.OFFER_RELEASED,
                "Offer Released",
                companyName + " released an offer for " + jobTitle + " to " + studentName + ".",
                "OFFER",
                offerId,
                "/admin/offers",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent offerAccepted(Offer offer) {
        Application application = offer.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long offerId = offer.getId();
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String jobTitle = offer.getJobTitle() != null ? offer.getJobTitle() : safeJobTitle(drive);
        String eventKey = "OFFER:" + offerId + ":ACCEPTED";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.OFFER_ACCEPTED,
                "Offer Accepted",
                "You accepted the offer for " + jobTitle + " at " + companyName + ".",
                "OFFER",
                offerId,
                "/student/offers",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.OFFER_ACCEPTED,
                "Offer Accepted by Candidate",
                studentName + " accepted the offer for " + jobTitle + ".",
                "OFFER",
                offerId,
                "/company/offers",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.OFFER_ACCEPTED,
                "Offer Accepted",
                studentName + " accepted the offer for " + jobTitle + " at " + companyName + ".",
                "OFFER",
                offerId,
                "/admin/offers",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent offerRejected(Offer offer) {
        Application application = offer.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long offerId = offer.getId();
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String jobTitle = offer.getJobTitle() != null ? offer.getJobTitle() : safeJobTitle(drive);
        String eventKey = "OFFER:" + offerId + ":REJECTED";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.OFFER_REJECTED,
                "Offer Declined",
                "You declined the offer for " + jobTitle + " at " + companyName + ".",
                "OFFER",
                offerId,
                "/student/offers",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.OFFER_REJECTED,
                "Offer Declined by Candidate",
                studentName + " declined the offer for " + jobTitle + ".",
                "OFFER",
                offerId,
                "/company/offers",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.OFFER_REJECTED,
                "Offer Declined",
                studentName + " declined the offer for " + jobTitle + " at " + companyName + ".",
                "OFFER",
                offerId,
                "/admin/offers",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent offerWithdrawn(Offer offer, boolean notifyStudent) {
        Application application = offer.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long offerId = offer.getId();
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String jobTitle = offer.getJobTitle() != null ? offer.getJobTitle() : safeJobTitle(drive);
        String eventKey = "OFFER:" + offerId + ":WITHDRAWN";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        if (notifyStudent) {
            addRecipientItem(
                    items,
                    studentUser,
                    NotificationType.OFFER_WITHDRAWN,
                    "Offer Withdrawn",
                    "The offer for " + jobTitle + " at " + companyName + " has been withdrawn.",
                    "OFFER",
                    offerId,
                    "/student/offers",
                    eventKey
            );
        }
        addRecipientItem(
                items,
                companyUser,
                NotificationType.OFFER_WITHDRAWN,
                "Offer Withdrawn",
                "Offer for " + jobTitle + " to " + studentName + " has been withdrawn.",
                "OFFER",
                offerId,
                "/company/offers",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.OFFER_WITHDRAWN,
                "Offer Withdrawn",
                "Offer for " + jobTitle + " to " + studentName + " at " + companyName + " was withdrawn.",
                "OFFER",
                offerId,
                "/admin/offers",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    public static PlacementNotificationEvent offerExpired(Offer offer) {
        Application application = offer.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long offerId = offer.getId();
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String jobTitle = offer.getJobTitle() != null ? offer.getJobTitle() : safeJobTitle(drive);
        String eventKey = "OFFER:" + offerId + ":EXPIRED";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                NotificationType.OFFER_EXPIRED,
                "Offer Expired",
                "Your offer for " + jobTitle + " at " + companyName + " has expired.",
                "OFFER",
                offerId,
                "/student/offers",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                NotificationType.OFFER_EXPIRED,
                "Offer Expired",
                "The offer for " + jobTitle + " to " + studentName + " has expired.",
                "OFFER",
                offerId,
                "/company/offers",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.OFFER_EXPIRED,
                "Offer Expired",
                "Offer for " + jobTitle + " to " + studentName + " at " + companyName + " expired.",
                "OFFER",
                offerId,
                "/admin/offers",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    private static PlacementNotificationEvent buildInterviewEvent(
            Interview interview,
            NotificationType type,
            String title,
            String eventKey
    ) {
        Application application = interview.getApplication();
        PlacementDrive drive = application != null ? application.getDrive() : null;
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application != null && application.getStudent() != null ? application.getStudent().getUser() : null;
        User companyUser = company != null ? company.getUser() : null;
        Long interviewId = interview.getId();
        String roundName = safeRoundName(interview);
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Candidate");
        String scheduledStr = interview.getScheduledAt() != null
                ? interview.getScheduledAt().format(DATE_TIME_FORMATTER)
                : "upcoming schedule";
        String modeStr = interview.getInterviewMode() != null ? interview.getInterviewMode().name() : "SCHEDULED";
        String verb = type == NotificationType.INTERVIEW_RESCHEDULED ? "rescheduled to" : "scheduled for";

        List<NotificationDeliveryItem> items = new ArrayList<>();
        addRecipientItem(
                items,
                studentUser,
                type,
                title,
                "Your " + roundName + " interview for " + jobTitle + " at " + companyName
                        + " is " + verb + " " + scheduledStr + " (" + modeStr + ").",
                "INTERVIEW",
                interviewId,
                "/student/interviews",
                eventKey
        );
        addRecipientItem(
                items,
                companyUser,
                type,
                title,
                roundName + " interview for " + studentName + " (" + jobTitle
                        + ") is " + verb + " " + scheduledStr + " (" + modeStr + ").",
                "INTERVIEW",
                interviewId,
                "/company/interviews",
                eventKey
        );

        NotificationDeliveryItem adminTemplate = new NotificationDeliveryItem(
                null,
                null,
                null,
                type,
                title,
                roundName + " interview for " + studentName + " at " + companyName
                        + " (" + jobTitle + ") is " + verb + " " + scheduledStr + ".",
                "INTERVIEW",
                interviewId,
                "/admin/interviews",
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate, resolveStudentBranches(application));
    }

    private static Set<DepartmentBranch> resolveStudentBranches(Application application) {
        if (application == null || application.getStudent() == null) {
            return Set.of();
        }
        DepartmentBranch branch = DriveEligibilityCalculator.resolveAuthoritativeStudentBranch(application.getStudent());
        return branch != null ? Set.of(branch) : Set.of();
    }

    private static Set<DepartmentBranch> resolveDriveBranches(PlacementDrive drive) {
        if (drive == null) {
            return Set.of();
        }
        Collection<String> rawBranches = drive.getEligibleBranches();
        if (rawBranches == null || rawBranches.isEmpty()) {
            return Set.of();
        }
        Set<DepartmentBranch> parsed = new LinkedHashSet<>();
        for (String raw : rawBranches) {
            DepartmentBranch.fromCode(raw).ifPresent(parsed::add);
        }
        return parsed;
    }

    private static String companyApplicantsUrl(Long driveId) {
        return driveId != null ? "/company/applicants?driveId=" + driveId : "/company/applicants";
    }

    private static void addRecipientItem(
            List<NotificationDeliveryItem> items,
            User user,
            NotificationType type,
            String title,
            String message,
            String relatedEntityType,
            Long relatedEntityId,
            String actionUrl,
            String eventKey
    ) {
        if (user == null || user.getId() == null) {
            return;
        }
        items.add(new NotificationDeliveryItem(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                type,
                title,
                message,
                relatedEntityType,
                relatedEntityId,
                actionUrl,
                eventKey
        ));
    }

    private static String safeCompanyName(Company company) {
        return company != null && company.getCompanyName() != null ? company.getCompanyName() : "Company";
    }

    private static String safeJobTitle(PlacementDrive drive) {
        return drive != null && drive.getJobTitle() != null ? drive.getJobTitle() : "Placement Role";
    }

    private static String safeUserName(User user, String fallback) {
        return user != null && user.getFullName() != null ? user.getFullName() : fallback;
    }

    private static String safeRoundName(Interview interview) {
        return interview.getRoundName() != null ? interview.getRoundName() : "Interview";
    }

    private static String normalizeFeedbackText(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().replaceAll("\\s+", " ");
    }

    private static String shortHash(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                digest.update(part.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) '|');
            }
            byte[] hash = digest.digest();
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException ex) {
            return Integer.toHexString(String.join("|", parts).hashCode());
        }
    }
}
