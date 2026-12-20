package com.placement.notification.entity;

/**
 * Domain categories for event-driven notifications and administrative announcements.
 */
public enum NotificationType {
    APPLICATION_SUBMITTED,
    APPLICATION_UNDER_REVIEW,
    APPLICATION_SHORTLISTED,
    APPLICATION_REJECTED,
    APPLICATION_SELECTED,
    APPLICATION_WITHDRAWN,
    INTERVIEW_SCHEDULED,
    INTERVIEW_RESCHEDULED,
    INTERVIEW_CANCELLED,
    INTERVIEW_COMPLETED,
    OFFER_RELEASED,
    OFFER_ACCEPTED,
    OFFER_REJECTED,
    OFFER_WITHDRAWN,
    OFFER_EXPIRED,
    PLACEMENT_ANNOUNCEMENT,
    GENERAL_ANNOUNCEMENT,
    SYSTEM_NOTIFICATION;

    public boolean isAnnouncementType() {
        return this == PLACEMENT_ANNOUNCEMENT || this == GENERAL_ANNOUNCEMENT;
    }
}
