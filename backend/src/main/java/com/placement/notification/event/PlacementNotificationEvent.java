package com.placement.notification.event;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.auth.entity.User;
import com.placement.company.entity.Company;
import com.placement.interview.entity.Interview;
import com.placement.notification.entity.NotificationType;
import com.placement.offer.entity.Offer;
import com.placement.placement.entity.PlacementDrive;
import lombok.Getter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/**
 * Immutable domain event carrying safe notification payloads across Application, Interview,
 * and Offer lifecycle transitions so persistence and email delivery execute strictly after commit.
 */
@Getter
public class PlacementNotificationEvent {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private final List<NotificationDeliveryItem> items;
    private final NotificationDeliveryItem adminTemplate;

    private PlacementNotificationEvent(
            List<NotificationDeliveryItem> items,
            NotificationDeliveryItem adminTemplate
    ) {
        this.items = List.copyOf(items);
        this.adminTemplate = adminTemplate;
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
                "/student/applications/" + appId,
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
                driveId != null ? "/company/applications?driveId=" + driveId : "/company/applications",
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
                "/admin/applications/" + appId,
                eventKey
        );
        return new PlacementNotificationEvent(items, adminTemplate);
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
            case APPLIED -> NotificationType.APPLICATION_SUBMITTED;
        };

        Long appId = application.getId();
        PlacementDrive drive = application.getDrive();
        Company company = drive != null ? drive.getCompany() : null;
        User studentUser = application.getStudent() != null ? application.getStudent().getUser() : null;
        String jobTitle = safeJobTitle(drive);
        String companyName = safeCompanyName(company);
        String studentName = safeUserName(studentUser, "Student");
        String eventKey = "APP:" + appId + ":STATUS:" + newStatus.name();

        String title;
        String studentMessage;
        switch (newStatus) {
            case UNDER_REVIEW -> {
                title = "Application Under Review";
                studentMessage = "Your application for " + jobTitle + " at " + companyName + " is now under review.";
            }
            case SHORTLISTED -> {
                title = "Application Shortlisted";
                studentMessage = "Good news! You have been shortlisted for " + jobTitle + " at " + companyName + ".";
            }
            case SELECTED -> {
                title = "Application Selected";
                studentMessage = "Congratulations! You have been selected for " + jobTitle + " at " + companyName + ".";
            }
            case REJECTED -> {
                title = "Application Status Update";
                studentMessage = "Your application for " + jobTitle + " at " + companyName + " was not moved forward.";
            }
            case WITHDRAWN -> {
                title = "Application Withdrawn";
                studentMessage = "Your application for " + jobTitle + " at " + companyName + " has been withdrawn.";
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
                "/student/applications/" + appId,
                eventKey
        );

        NotificationDeliveryItem adminTemplate = newStatus == ApplicationStatus.SELECTED
                ? new NotificationDeliveryItem(
                null,
                null,
                null,
                NotificationType.APPLICATION_SELECTED,
                "Candidate Selected",
                studentName + " was selected for " + jobTitle + " at " + companyName + ".",
                "APPLICATION",
                appId,
                "/admin/applications/" + appId,
                eventKey
        )
                : null;

        return new PlacementNotificationEvent(items, adminTemplate);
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
                "/student/applications/" + appId,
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
                driveId != null ? "/company/applications?driveId=" + driveId : "/company/applications",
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
                "/admin/applications/" + appId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
                "/student/interviews/" + interviewId,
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
                "/company/interviews/" + interviewId,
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
                "/admin/interviews/" + interviewId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
                "/student/interviews/" + interviewId,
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
                "/company/interviews/" + interviewId,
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
                "/admin/interviews/" + interviewId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
                "/student/offers/" + offerId,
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
                "/company/offers/" + offerId,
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
                "/admin/offers/" + offerId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
                "/student/offers/" + offerId,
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
                "/company/offers/" + offerId,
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
                "/admin/offers/" + offerId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
                "/student/offers/" + offerId,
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
                "/company/offers/" + offerId,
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
                "/admin/offers/" + offerId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
                    "/student/offers/" + offerId,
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
                "/company/offers/" + offerId,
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
                "/admin/offers/" + offerId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
                "/student/offers/" + offerId,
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
                "/company/offers/" + offerId,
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
                "/admin/offers/" + offerId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
                "/student/interviews/" + interviewId,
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
                "/company/interviews/" + interviewId,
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
                "/admin/interviews/" + interviewId,
                eventKey
        );

        return new PlacementNotificationEvent(items, adminTemplate);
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
