package com.placement.interview.dto;

import com.placement.interview.entity.InterviewRecommendation;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Confidential interview feedback summary exposed only to Admin and owning Company.
 */
@Getter
@Builder
public class InterviewFeedbackResponse {

    private final Integer technicalRating;
    private final Integer communicationRating;
    private final Integer problemSolvingRating;
    private final BigDecimal overallScore;
    private final String strengths;
    private final String areasOfImprovement;
    private final String interviewRemarks;
    private final InterviewRecommendation recommendation;
    private final LocalDateTime submittedAt;
    private final Long submittedByUserId;
}
