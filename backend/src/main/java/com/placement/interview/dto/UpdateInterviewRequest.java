package com.placement.interview.dto;

import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewType;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Request payload for rescheduling or updating an interview round.
 */
@Getter
@Setter
public class UpdateInterviewRequest {

    @NotBlank(message = "Round name is required")
    @Size(min = 2, max = 150, message = "Round name must be between 2 and 150 characters")
    private String roundName;

    @NotNull(message = "Round number is required")
    @Min(value = 1, message = "Round number must be at least 1")
    @Max(value = 20, message = "Round number must not exceed 20")
    private Integer roundNumber;

    @NotNull(message = "Interview type is required")
    private InterviewType interviewType;

    @NotNull(message = "Interview mode is required")
    private InterviewMode interviewMode;

    @NotNull(message = "Scheduled date and time is required")
    private LocalDateTime scheduledAt;

    @NotNull(message = "Duration in minutes is required")
    @Min(value = 1, message = "Interview duration must be positive")
    private Integer durationMinutes;

    @Size(max = 500, message = "Meeting link must not exceed 500 characters")
    @Pattern(
            regexp = "^$|^https?://[^\\s]+$",
            message = "Meeting link must start with http:// or https://"
    )
    private String meetingLink;

    @Size(max = 300, message = "Interview location must not exceed 300 characters")
    private String interviewLocation;

    @NotBlank(message = "Interviewer name is required")
    @Size(min = 2, max = 150, message = "Interviewer name must be between 2 and 150 characters")
    private String interviewerName;

    @NotBlank(message = "Interviewer email is required")
    @Email(message = "Interviewer email must be a valid email address")
    @Size(max = 255, message = "Interviewer email must not exceed 255 characters")
    private String interviewerEmail;

    @Size(max = 1000, message = "Internal remarks must not exceed 1000 characters")
    private String internalRemarks;
}
