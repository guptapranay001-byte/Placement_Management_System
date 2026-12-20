package com.placement.student.dto;

import com.placement.student.entity.Gender;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class PersonalInfoDto {

    @Pattern(regexp = "^$|^[0-9+\\-\\s]{7,20}$", message = "Phone number must be 7-20 valid characters")
    private String phone;

    @Pattern(regexp = "^$|^[0-9+\\-\\s]{7,20}$", message = "Alternate phone number must be 7-20 valid characters")
    private String alternatePhone;

    @Past(message = "Date of birth must be in the past")
    private LocalDate dateOfBirth;

    private Gender gender;

    @Size(max = 255, message = "Address must not exceed 255 characters")
    private String address;

    @Size(max = 100, message = "City must not exceed 100 characters")
    private String city;

    @Size(max = 100, message = "State must not exceed 100 characters")
    private String state;

    @Pattern(regexp = "^$|^[A-Za-z0-9\\-\\s]{4,15}$", message = "Pincode must be 4-15 alphanumeric characters")
    private String pincode;

    @Pattern(regexp = "^$|^https?://.*", message = "LinkedIn URL must start with http:// or https://")
    @Size(max = 300, message = "LinkedIn URL must not exceed 300 characters")
    private String linkedinUrl;

    @Pattern(regexp = "^$|^https?://.*", message = "GitHub URL must start with http:// or https://")
    @Size(max = 300, message = "GitHub URL must not exceed 300 characters")
    private String githubUrl;

    @Pattern(regexp = "^$|^https?://.*", message = "Portfolio URL must start with http:// or https://")
    @Size(max = 300, message = "Portfolio URL must not exceed 300 characters")
    private String portfolioUrl;

    @Size(max = 1000, message = "Bio must not exceed 1000 characters")
    private String bio;
}
