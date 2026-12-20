package com.placement.interview.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for scheduling a new interview linked to an application.
 */
@Getter
@Setter
public class ScheduleInterviewRequest extends UpdateInterviewRequest {

    @NotNull(message = "Application ID is required")
    private Long applicationId;
}
