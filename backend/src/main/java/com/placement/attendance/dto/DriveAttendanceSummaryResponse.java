package com.placement.attendance.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class DriveAttendanceSummaryResponse {

    private final Long driveId;
    private final String companyName;
    private final String jobTitle;
    private final long totalApplicants;
    private final long totalMarked;
    private final long totalPresent;
    private final long totalAbsent;
    private final long unmarkedCount;
    private final BigDecimal attendanceCompletionPercentage;
    private final BigDecimal appearancePercentage;
}
