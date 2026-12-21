package com.placement.attendance.dto;

import com.placement.attendance.entity.AttendanceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class BulkAttendanceRequest {

    @NotNull(message = "Drive ID is required")
    private Long driveId;

    @NotEmpty(message = "Attendance records must not be empty")
    @Size(max = 500, message = "Attendance records must not exceed 500 entries per request")
    @Valid
    private List<BulkAttendanceItem> attendanceRecords;

    @Getter
    @Setter
    public static class BulkAttendanceItem {

        @NotNull(message = "Application ID is required")
        private Long applicationId;

        @NotNull(message = "Attendance status is required")
        private AttendanceStatus status;

        @Size(max = 500, message = "Remarks must not exceed 500 characters")
        private String remarks;
    }
}
