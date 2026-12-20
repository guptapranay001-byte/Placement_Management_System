package com.placement.attendance.dto;

import com.placement.attendance.entity.AttendanceStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class StudentAttendanceResponse {

    private final Long id;
    private final Long applicationId;
    private final Long driveId;
    private final String driveName;
    private final String companyName;
    private final String jobTitle;
    private final AttendanceStatus status;
    private final LocalDateTime attendanceDate;
    private final LocalDateTime updatedAt;
}
