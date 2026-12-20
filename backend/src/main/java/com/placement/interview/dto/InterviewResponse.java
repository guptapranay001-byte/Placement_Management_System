package com.placement.interview.dto;

import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Full interview details with role-aware masking of confidential feedback and internal remarks.
 */
@Getter
@Builder
public class InterviewResponse {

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
    private final String interviewerEmail;
    private final InterviewStatus status;

    private final boolean feedbackSubmitted;
    private final BigDecimal interviewScore;
    private final InterviewFeedbackResponse feedback;
    private final String internalRemarks;

    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
}
