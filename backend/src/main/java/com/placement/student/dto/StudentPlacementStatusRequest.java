package com.placement.student.dto;

import com.placement.student.entity.PlacementStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class StudentPlacementStatusRequest {

    @NotNull(message = "Placement status is required")
    private PlacementStatus placementStatus;
}
