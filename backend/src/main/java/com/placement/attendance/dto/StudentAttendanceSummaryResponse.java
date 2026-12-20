package com.placement.attendance.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class StudentAttendanceSummaryResponse {

    private final long totalDrivesAppliedFor;
    private final long totalDrivesWithAttendanceMarked;
    private final long totalDrivesAppearedFor;
    private final long totalDrivesMarkedAbsent;
    private final long pendingUnmarkedAttendanceCount;
    private final BigDecimal overallAppearancePercentage;
}
