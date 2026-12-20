package com.placement.application.dto;

import com.placement.application.entity.ApplicationStatus;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Full application details including academic snapshot, drive/company details, safe resume availability,
 * and authorized review remarks.
 */
@Getter
@Builder
public class ApplicationResponse {

    private final Long id;

    private final Long studentId;
    private final String studentName;
    private final String studentEmail;
    private final String enrollmentNumber;
    private final String collegeName;
    private final String course;
    private final String branch;
    private final Integer currentSemester;
    private final Integer graduationYear;
    private final BigDecimal cgpa;
    private final Integer activeBacklogs;

    private final Long driveId;
    private final Long companyId;
    private final String companyName;
    private final String jobTitle;
    private final String jobLocation;
    private final WorkMode workMode;
    private final EmploymentType employmentType;
    private final DriveStatus driveStatus;

    private final ApplicationStatus status;
    private final LocalDateTime appliedAt;
    private final LocalDateTime updatedAt;
    private final LocalDateTime withdrawnAt;

    private final boolean resumeAvailable;
    private final Long resumeId;
    private final String resumeOriginalFilename;
    private final Integer resumeVersionNumber;

    private final String remarks;
    private final String rejectionReason;
}
