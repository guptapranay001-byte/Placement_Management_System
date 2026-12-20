package com.placement.application.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for a student applying to a placement drive.
 * Student identity is derived strictly from the JWT principal.
 */
@Getter
@Setter
public class ApplyDriveRequest {

    @NotNull(message = "Drive ID is required")
    private Long driveId;
}
