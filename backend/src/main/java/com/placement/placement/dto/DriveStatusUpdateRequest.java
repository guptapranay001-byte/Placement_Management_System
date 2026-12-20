package com.placement.placement.dto;

import com.placement.placement.entity.DriveStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class DriveStatusUpdateRequest {

    @NotNull(message = "Drive status is required")
    private DriveStatus status;
}
