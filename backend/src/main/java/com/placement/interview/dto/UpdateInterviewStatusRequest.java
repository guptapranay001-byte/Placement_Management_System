package com.placement.interview.dto;

import com.placement.interview.entity.InterviewStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload to update the status of a scheduled interview.
 */
@Getter
@Setter
public class UpdateInterviewStatusRequest {

    @NotNull(message = "Interview status is required")
    private InterviewStatus status;

    @Size(max = 1000, message = "Internal remarks must not exceed 1000 characters")
    private String internalRemarks;
}
