package com.placement.interview.dto;

import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewRecommendation;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Compact interview listing DTO for paginated admin, company, and student schedules.
 */
@Getter
@Builder
public class InterviewSummaryResponse {

    private final Long id;
    private final Long applicationId;

    private final Long studentId;
    private final String studentName;
    private final String studentEmail;
    private final String enrollmentNumber;

    private final Long driveId;
    private final Long companyId;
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
    private final String interviewerName;
    private final InterviewStatus status;

    private final boolean feedbackSubmitted;
    private final BigDecimal interviewScore;
    private final InterviewRecommendation recommendation;
}
