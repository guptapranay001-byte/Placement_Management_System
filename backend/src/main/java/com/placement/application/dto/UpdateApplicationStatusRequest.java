package com.placement.application.dto;

import com.placement.application.entity.ApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for admin or owning company to advance or update a candidate's application review status.
 */
@Getter
@Setter
public class UpdateApplicationStatusRequest {

    @NotNull(message = "Application status is required")
    private ApplicationStatus status;

    @Size(max = 1000, message = "Remarks must not exceed 1000 characters")
    private String remarks;

    @Size(max = 1000, message = "Rejection reason must not exceed 1000 characters")
    private String rejectionReason;
}
