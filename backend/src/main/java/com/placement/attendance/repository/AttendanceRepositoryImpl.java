package com.placement.attendance.repository;

import com.placement.application.entity.ApplicationStatus;
import com.placement.attendance.dto.AttendanceResponse;
import com.placement.attendance.dto.StudentAttendanceResponse;
import com.placement.attendance.entity.Attendance;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.common.util.CriteriaPageSupport;
import com.placement.placement.entity.DriveStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

import java.time.LocalDateTime;
import java.util.List;

public class AttendanceRepositoryImpl implements AttendanceRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<AttendanceResponse> findAdminSummaryPage(
            @Nullable Specification<Attendance> spec,
            Pageable pageable
    ) {
        return CriteriaPageSupport.findProjectedPage(
                entityManager,
                Attendance.class,
                spec,
                pageable,
                (root, cb) -> {
                    Join<Object, Object> app = CriteriaPageSupport.getOrCreateJoin(root, "application", JoinType.INNER);
                    Join<Object, Object> student = CriteriaPageSupport.getOrCreateJoin(app, "student", JoinType.INNER);
                    Join<Object, Object> studentUser = CriteriaPageSupport.getOrCreateJoin(student, "user", JoinType.INNER);
                    Join<Object, Object> drive = CriteriaPageSupport.getOrCreateJoin(app, "drive", JoinType.INNER);
                    Join<Object, Object> company = CriteriaPageSupport.getOrCreateJoin(drive, "company", JoinType.INNER);
                    Join<Object, Object> markedBy = CriteriaPageSupport.getOrCreateJoin(root, "markedBy", JoinType.INNER);
                    return List.of(
                            root.get("id"),
                            app.get("id"),
                            student.get("id"),
                            studentUser.get("fullName"),
                            studentUser.get("email"),
                            student.get("enrollmentNumber"),
                            student.get("branch"),
                            student.get("graduationYear"),
                            drive.get("id"),
                            company.get("id"),
                            company.get("companyName"),
                            drive.get("jobTitle"),
                            drive.get("status"),
                            app.get("status"),
                            root.get("attendanceStatus"),
                            root.get("remarks"),
                            markedBy.get("id"),
                            markedBy.get("fullName"),
                            root.get("createdAt"),
                            root.get("updatedAt")
                    );
                },
                tuple -> AttendanceResponse.builder()
                        .id(tuple.get(0, Long.class))
                        .applicationId(tuple.get(1, Long.class))
                        .studentId(tuple.get(2, Long.class))
                        .studentName(tuple.get(3, String.class))
                        .studentEmail(tuple.get(4, String.class))
                        .enrollmentNumber(tuple.get(5, String.class))
                        .branch(tuple.get(6, String.class))
                        .graduationYear(tuple.get(7, Integer.class))
                        .driveId(tuple.get(8, Long.class))
                        .companyId(tuple.get(9, Long.class))
                        .companyName(tuple.get(10, String.class))
                        .jobTitle(tuple.get(11, String.class))
                        .driveStatus(tuple.get(12, DriveStatus.class))
                        .applicationStatus(tuple.get(13, ApplicationStatus.class))
                        .status(tuple.get(14, AttendanceStatus.class))
                        .remarks(tuple.get(15, String.class))
                        .markedByUserId(tuple.get(16, Long.class))
                        .markedByName(tuple.get(17, String.class))
                        .markedAt(tuple.get(18, LocalDateTime.class))
                        .updatedAt(tuple.get(19, LocalDateTime.class))
                        .build()
        );
    }

    @Override
    public Page<StudentAttendanceResponse> findStudentSummaryPage(
            @Nullable Specification<Attendance> spec,
            Pageable pageable
    ) {
        return CriteriaPageSupport.findProjectedPage(
                entityManager,
                Attendance.class,
                spec,
                pageable,
                (root, cb) -> {
                    Join<Object, Object> app = CriteriaPageSupport.getOrCreateJoin(root, "application", JoinType.INNER);
                    Join<Object, Object> drive = CriteriaPageSupport.getOrCreateJoin(app, "drive", JoinType.INNER);
                    Join<Object, Object> company = CriteriaPageSupport.getOrCreateJoin(drive, "company", JoinType.INNER);
                    return List.of(
                            root.get("id"),
                            app.get("id"),
                            drive.get("id"),
                            company.get("companyName"),
                            drive.get("jobTitle"),
                            root.get("attendanceStatus"),
                            root.get("createdAt"),
                            root.get("updatedAt")
                    );
                },
                tuple -> {
                    String companyName = tuple.get(3, String.class);
                    String jobTitle = tuple.get(4, String.class);
                    return StudentAttendanceResponse.builder()
                            .id(tuple.get(0, Long.class))
                            .applicationId(tuple.get(1, Long.class))
                            .driveId(tuple.get(2, Long.class))
                            .driveName(companyName + " - " + jobTitle)
                            .companyName(companyName)
                            .jobTitle(jobTitle)
                            .status(tuple.get(5, AttendanceStatus.class))
                            .attendanceDate(tuple.get(6, LocalDateTime.class))
                            .updatedAt(tuple.get(7, LocalDateTime.class))
                            .build();
                }
        );
    }
}
