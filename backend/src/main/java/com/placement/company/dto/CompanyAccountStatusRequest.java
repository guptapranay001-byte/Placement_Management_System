package com.placement.company.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CompanyAccountStatusRequest {

    @NotNull(message = "Enabled flag is required")
    private Boolean enabled;
}
