package com.placement.attendance.repository;

import com.placement.attendance.dto.AttendanceResponse;
import com.placement.attendance.dto.StudentAttendanceResponse;
import com.placement.attendance.entity.Attendance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

public interface AttendanceRepositoryCustom {

    Page<AttendanceResponse> findAdminSummaryPage(@Nullable Specification<Attendance> spec, Pageable pageable);

    Page<StudentAttendanceResponse> findStudentSummaryPage(@Nullable Specification<Attendance> spec, Pageable pageable);
}
