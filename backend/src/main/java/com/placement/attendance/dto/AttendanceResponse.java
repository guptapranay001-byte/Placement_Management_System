package com.placement.attendance.dto;

import com.placement.application.entity.ApplicationStatus;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.placement.entity.DriveStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class AttendanceResponse {

    private final Long id;
    private final Long applicationId;

    private final Long studentId;
    private final String studentName;
    private final String studentEmail;
    private final String enrollmentNumber;
    private final String branch;
    private final Integer graduationYear;

    private final Long driveId;
    private final Long companyId;
    private final String companyName;
    private final String jobTitle;
    private final DriveStatus driveStatus;

    private final ApplicationStatus applicationStatus;
    private final AttendanceStatus status;
    private final String remarks;

    private final Long markedByUserId;
    private final String markedByName;
    private final LocalDateTime markedAt;
    private final LocalDateTime updatedAt;
}
