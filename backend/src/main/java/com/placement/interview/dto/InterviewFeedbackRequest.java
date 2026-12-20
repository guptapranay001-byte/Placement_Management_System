package com.placement.interview.dto;

import com.placement.interview.entity.InterviewRecommendation;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Request payload for submitting structured interviewer evaluation and scores.
 */
@Getter
@Setter
public class InterviewFeedbackRequest {

    @NotNull(message = "Technical knowledge rating is required")
    @Min(value = 1, message = "Technical knowledge rating must be between 1 and 10")
    @Max(value = 10, message = "Technical knowledge rating must be between 1 and 10")
    private Integer technicalRating;

    @NotNull(message = "Communication rating is required")
    @Min(value = 1, message = "Communication rating must be between 1 and 10")
    @Max(value = 10, message = "Communication rating must be between 1 and 10")
    private Integer communicationRating;

    @NotNull(message = "Problem-solving rating is required")
    @Min(value = 1, message = "Problem-solving rating must be between 1 and 10")
    @Max(value = 10, message = "Problem-solving rating must be between 1 and 10")
    private Integer problemSolvingRating;

    @NotNull(message = "Overall score is required")
    @DecimalMin(value = "0.00", message = "Overall score must be at least 0.00")
    @DecimalMax(value = "100.00", message = "Overall score must not exceed 100.00")
    private BigDecimal overallScore;

    @NotBlank(message = "Strengths summary is required")
    @Size(max = 1000, message = "Strengths must not exceed 1000 characters")
    private String strengths;

    @Size(max = 1000, message = "Areas of improvement must not exceed 1000 characters")
    private String areasOfImprovement;

    @Size(max = 1000, message = "Interview remarks must not exceed 1000 characters")
    private String interviewRemarks;

    @NotNull(message = "Recommendation is required")
    private InterviewRecommendation recommendation;
}
