package com.placement.interview.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Confidential structured interviewer feedback and overall score stored with {@link Interview}.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class InterviewFeedback {

    @Column(name = "technical_rating")
    private Integer technicalRating;

    @Column(name = "communication_rating")
    private Integer communicationRating;

    @Column(name = "problem_solving_rating")
    private Integer problemSolvingRating;

    @Column(name = "interview_score", precision = 5, scale = 2)
    private BigDecimal overallScore;

    @Column(name = "strengths", length = 1000)
    private String strengths;

    @Column(name = "areas_of_improvement", length = 1000)
    private String areasOfImprovement;

    @Column(name = "interview_remarks", length = 1000)
    private String interviewRemarks;

    @Enumerated(EnumType.STRING)
    @Column(name = "recommendation", length = 30)
    private InterviewRecommendation recommendation;

    @Column(name = "feedback_submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "feedback_submitted_by_user_id")
    private Long submittedByUserId;
}
