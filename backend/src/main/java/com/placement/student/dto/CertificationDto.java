package com.placement.student.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class CertificationDto {

    @NotBlank(message = "Certification title is required")
    @Size(max = 150, message = "Certification title must not exceed 150 characters")
    private String title;

    @NotBlank(message = "Issuing organization is required")
    @Size(max = 150, message = "Issuing organization must not exceed 150 characters")
    private String issuingOrganization;

    private LocalDate issueDate;

    private LocalDate expiryDate;

    @Size(max = 120, message = "Credential ID must not exceed 120 characters")
    private String credentialId;

    @Pattern(regexp = "^$|^https?://.*", message = "Credential URL must start with http:// or https://")
    @Size(max = 500, message = "Credential URL must not exceed 500 characters")
    private String credentialUrl;
}
