package com.placement.student.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class StudentProfileRequest {

    @Valid
    private PersonalInfoDto personalInfo;

    @NotNull(message = "Academic details are required")
    @Valid
    private AcademicDetailsDto academicDetails;

    @Valid
    private EducationDetailsDto educationDetails;

    private List<@NotBlank(message = "Skill name must not be blank") @Size(max = 80, message = "Skill name must not exceed 80 characters") String> skills = new ArrayList<>();

    @Valid
    private List<CertificationDto> certifications = new ArrayList<>();
}
