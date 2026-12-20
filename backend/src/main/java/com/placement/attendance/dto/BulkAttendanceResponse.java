package com.placement.attendance.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class BulkAttendanceResponse {

    private final Long driveId;
    private final String companyName;
    private final String jobTitle;
    private final int totalMarked;
    private final List<AttendanceResponse> records;
}
