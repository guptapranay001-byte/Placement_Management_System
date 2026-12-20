package com.placement.company.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UpdateRecruiterInfoRequest {

    @NotNull(message = "Recruiter information is required")
    @Valid
    private RecruiterInfoDto recruiterInfo;
}
