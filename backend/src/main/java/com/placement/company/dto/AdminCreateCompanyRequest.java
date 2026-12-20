package com.placement.company.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminCreateCompanyRequest extends CompanyProfileRequest {

    @NotNull(message = "User ID is required")
    private Long userId;
}
