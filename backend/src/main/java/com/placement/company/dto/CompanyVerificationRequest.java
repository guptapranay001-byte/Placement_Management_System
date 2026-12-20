package com.placement.company.dto;

import com.placement.company.entity.CompanyVerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CompanyVerificationRequest {

    @NotNull(message = "Verification status is required")
    private CompanyVerificationStatus verificationStatus;

    @Size(max = 500, message = "Verification remarks must not exceed 500 characters")
    private String verificationRemarks;
}
