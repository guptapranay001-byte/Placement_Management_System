package com.placement.student.dto;

import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.VerificationStatus;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class StudentSummaryResponse {

    private final Long id;
    private final Long userId;
    private final String fullName;
    private final String email;
    private final String enrollmentNumber;
    private final String collegeName;
    private final String course;
    private final String branch;
    private final Integer currentSemester;
    private final Integer graduationYear;
    private final BigDecimal cgpa;
    private final Integer activeBacklogs;
    private final VerificationStatus verificationStatus;
    private final PlacementStatus placementStatus;
    private final Integer profileCompletionPercentage;
    private final LocalDateTime updatedAt;
}
