package com.placement.attendance.service;

import com.placement.application.entity.Application;
import com.placement.attendance.dto.AttendanceResponse;
import com.placement.attendance.dto.StudentAttendanceResponse;
import com.placement.attendance.entity.Attendance;
import com.placement.auth.entity.User;
import com.placement.company.entity.Company;
import com.placement.placement.entity.PlacementDrive;
import com.placement.student.entity.Student;
import org.springframework.stereotype.Component;

/**
 * Maps {@link Attendance} entities to role-safe Admin and Student DTOs without exposing
 * admin remarks or marker internals on student views.
 */
@Component
public class AttendanceMapper {

    public AttendanceResponse toAdminResponse(Attendance attendance) {
        Application application = attendance.getApplication();
        Student student = application.getStudent();
        User studentUser = student.getUser();
        PlacementDrive drive = application.getDrive();
        Company company = drive.getCompany();
        User marker = attendance.getMarkedBy();

        return AttendanceResponse.builder()
                .id(attendance.getId())
                .applicationId(application.getId())
                .studentId(student.getId())
                .studentName(studentUser.getFullName())
                .studentEmail(studentUser.getEmail())
                .enrollmentNumber(student.getEnrollmentNumber())
                .branch(student.getBranch())
                .graduationYear(student.getGraduationYear())
                .driveId(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .jobTitle(drive.getJobTitle())
                .driveStatus(drive.getStatus())
                .applicationStatus(application.getStatus())
                .status(attendance.getAttendanceStatus())
                .remarks(attendance.getRemarks())
                .markedByUserId(marker.getId())
                .markedByName(marker.getFullName())
                .markedAt(attendance.getCreatedAt())
                .updatedAt(attendance.getUpdatedAt())
                .build();
    }

    public StudentAttendanceResponse toStudentResponse(Attendance attendance) {
        Application application = attendance.getApplication();
        PlacementDrive drive = application.getDrive();
        Company company = drive.getCompany();
        String driveLabel = company.getCompanyName() + " - " + drive.getJobTitle();

        return StudentAttendanceResponse.builder()
                .id(attendance.getId())
                .applicationId(application.getId())
                .driveId(drive.getId())
                .driveName(driveLabel)
                .companyName(company.getCompanyName())
                .jobTitle(drive.getJobTitle())
                .status(attendance.getAttendanceStatus())
                .attendanceDate(attendance.getCreatedAt())
                .updatedAt(attendance.getUpdatedAt())
                .build();
    }
}
