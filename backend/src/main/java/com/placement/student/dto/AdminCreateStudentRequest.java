package com.placement.student.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminCreateStudentRequest extends StudentProfileRequest {

    @NotNull(message = "User ID is required")
    private Long userId;
}
