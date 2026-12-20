package com.placement.application.dto;

import com.placement.application.entity.ApplicationStatus;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Compact application view for paginated student, admin, and company tables.
 */
@Getter
@Builder
public class ApplicationSummaryResponse {

    private final Long id;

    private final Long studentId;
    private final String studentName;
    private final String studentEmail;
    private final String enrollmentNumber;
    private final String branch;
    private final Integer graduationYear;
    private final BigDecimal cgpa;
    private final Integer activeBacklogs;

    private final Long driveId;
    private final Long companyId;
    private final String companyName;
    private final String jobTitle;

    private final ApplicationStatus status;
    private final LocalDateTime appliedAt;
    private final LocalDateTime updatedAt;
    private final LocalDateTime withdrawnAt;

    private final boolean resumeAvailable;
    private final Long resumeId;
    private final String resumeOriginalFilename;

    private final String remarks;
    private final String rejectionReason;
}
