package com.placement.application.entity;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle states and allowed transition rules for placement drive applications.
 */
public enum ApplicationStatus {
    APPLIED,
    UNDER_REVIEW,
    SHORTLISTED,
    REJECTED,
    SELECTED,
    WITHDRAWN,
    CANCELLED;

    private static final Map<ApplicationStatus, Set<ApplicationStatus>> REVIEW_TRANSITIONS;
    private static final Set<ApplicationStatus> WITHDRAWABLE_STATUSES =
            EnumSet.of(APPLIED, UNDER_REVIEW, SHORTLISTED);
    private static final Set<ApplicationStatus> ATTENDANCE_EXCLUDED_STATUSES =
            EnumSet.of(REJECTED, WITHDRAWN, CANCELLED);
    private static final Set<ApplicationStatus> DRIVE_CANCELLABLE_STATUSES =
            EnumSet.of(APPLIED, UNDER_REVIEW, SHORTLISTED, SELECTED);

    static {
        EnumMap<ApplicationStatus, Set<ApplicationStatus>> map = new EnumMap<>(ApplicationStatus.class);
        map.put(APPLIED, EnumSet.of(UNDER_REVIEW));
        map.put(UNDER_REVIEW, EnumSet.of(SHORTLISTED, REJECTED));
        map.put(SHORTLISTED, EnumSet.of(SELECTED, REJECTED));
        map.put(REJECTED, EnumSet.noneOf(ApplicationStatus.class));
        map.put(SELECTED, EnumSet.noneOf(ApplicationStatus.class));
        map.put(WITHDRAWN, EnumSet.noneOf(ApplicationStatus.class));
        map.put(CANCELLED, EnumSet.noneOf(ApplicationStatus.class));
        REVIEW_TRANSITIONS = Map.copyOf(map);
    }

    public Set<ApplicationStatus> allowedReviewerTargets() {
        return REVIEW_TRANSITIONS.getOrDefault(this, Set.of());
    }

    public boolean canReviewerTransitionTo(ApplicationStatus target) {
        return target != null && allowedReviewerTargets().contains(target);
    }

    public boolean isWithdrawable() {
        return WITHDRAWABLE_STATUSES.contains(this);
    }

    public boolean isTerminal() {
        return this == REJECTED || this == SELECTED || this == WITHDRAWN || this == CANCELLED;
    }

    public boolean isAttendanceEligible() {
        return !ATTENDANCE_EXCLUDED_STATUSES.contains(this);
    }

    public boolean isCancellableOnDriveCancel() {
        return DRIVE_CANCELLABLE_STATUSES.contains(this);
    }

    public static Set<ApplicationStatus> attendanceExcludedStatuses() {
        return ATTENDANCE_EXCLUDED_STATUSES;
    }

    public static Set<ApplicationStatus> driveCancellableStatuses() {
        return DRIVE_CANCELLABLE_STATUSES;
    }
}
