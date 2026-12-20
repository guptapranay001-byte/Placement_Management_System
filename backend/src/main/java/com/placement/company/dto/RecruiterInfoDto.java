package com.placement.company.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class RecruiterInfoDto {

    @NotBlank(message = "Recruiter name is required")
    @Size(min = 2, max = 150, message = "Recruiter name must be between 2 and 150 characters")
    private String name;

    @Size(max = 120, message = "Recruiter designation must not exceed 120 characters")
    private String designation;

    @NotBlank(message = "Recruiter email is required")
    @Email(message = "Recruiter email must be a valid email address")
    @Size(max = 255, message = "Recruiter email must not exceed 255 characters")
    private String email;

    @Pattern(regexp = "^$|^[0-9+\\-\\s]{7,20}$", message = "Recruiter phone must be 7-20 valid characters")
    private String phone;

    @Pattern(regexp = "^$|^https?://.*", message = "Recruiter LinkedIn URL must start with http:// or https://")
    @Size(max = 300, message = "Recruiter LinkedIn URL must not exceed 300 characters")
    private String linkedinUrl;
}
