package com.placement.company.dto;

import com.placement.company.entity.CompanySize;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CompanyProfileRequest {

    @NotBlank(message = "Company name is required")
    @Size(min = 2, max = 200, message = "Company name must be between 2 and 200 characters")
    private String companyName;

    @NotBlank(message = "Industry is required")
    @Size(max = 120, message = "Industry must not exceed 120 characters")
    private String industry;

    @Pattern(regexp = "^$|^https?://.*", message = "Website must start with http:// or https://")
    @Size(max = 255, message = "Website must not exceed 255 characters")
    private String website;

    @Size(max = 2000, message = "Description must not exceed 2000 characters")
    private String description;

    @NotBlank(message = "Location is required")
    @Size(max = 150, message = "Location must not exceed 150 characters")
    private String location;

    @NotNull(message = "Company size is required")
    private CompanySize companySize;

    @NotBlank(message = "Contact email is required")
    @Email(message = "Contact email must be a valid email address")
    @Size(max = 255, message = "Contact email must not exceed 255 characters")
    private String contactEmail;

    @Pattern(regexp = "^$|^[0-9+\\-\\s]{7,20}$", message = "Contact number must be 7-20 valid characters")
    private String contactNumber;

    @Pattern(regexp = "^$|^https?://.*", message = "Logo URL must start with http:// or https://")
    @Size(max = 500, message = "Logo URL must not exceed 500 characters")
    private String logoUrl;

    @NotNull(message = "Recruiter information is required")
    @Valid
    private RecruiterInfoDto recruiterInfo;
}
