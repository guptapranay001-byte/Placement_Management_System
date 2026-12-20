package com.placement.interview.entity;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle states and allowed status transitions for scheduled interviews.
 */
public enum InterviewStatus {
    SCHEDULED,
    RESCHEDULED,
    COMPLETED,
    CANCELLED,
    NO_SHOW;

    private static final Map<InterviewStatus, Set<InterviewStatus>> TRANSITIONS;

    static {
        EnumMap<InterviewStatus, Set<InterviewStatus>> map = new EnumMap<>(InterviewStatus.class);
        map.put(SCHEDULED, EnumSet.of(RESCHEDULED, COMPLETED, CANCELLED, NO_SHOW));
        map.put(RESCHEDULED, EnumSet.of(RESCHEDULED, COMPLETED, CANCELLED, NO_SHOW));
        map.put(COMPLETED, EnumSet.noneOf(InterviewStatus.class));
        map.put(CANCELLED, EnumSet.noneOf(InterviewStatus.class));
        map.put(NO_SHOW, EnumSet.noneOf(InterviewStatus.class));
        TRANSITIONS = Map.copyOf(map);
    }

    public Set<InterviewStatus> allowedNextStatuses() {
        return TRANSITIONS.getOrDefault(this, Set.of());
    }

    public boolean canTransitionTo(InterviewStatus target) {
        return target != null && allowedNextStatuses().contains(target);
    }

    public boolean isScheduleEditable() {
        return this == SCHEDULED || this == RESCHEDULED;
    }

    public boolean canAcceptFeedback() {
        return this == SCHEDULED || this == RESCHEDULED || this == COMPLETED;
    }
}
