package com.placement.student.dto;

import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.VerificationStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class StudentProfileResponse {

    private final Long id;
    private final Long userId;
    private final String fullName;
    private final String email;
    private final PersonalInfoDto personalInfo;
    private final AcademicDetailsDto academicDetails;
    private final EducationDetailsDto educationDetails;
    private final List<String> skills;
    private final List<CertificationDto> certifications;
    private final VerificationStatus verificationStatus;
    private final PlacementStatus placementStatus;
    private final String verificationRemarks;
    private final ProfileCompletionResponse profileCompletion;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
}
