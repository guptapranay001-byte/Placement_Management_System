package com.placement.attendance.repository;

import com.placement.attendance.entity.Attendance;
import com.placement.attendance.entity.AttendanceStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reusable JPA Specifications for filtered admin attendance lists, drive rosters, and student history.
 */
public final class AttendanceSpecifications {

    private AttendanceSpecifications() {
    }

    public static Specification<Attendance> filterForAdmin(
            Long driveId,
            Long applicationId,
            Long studentId,
            AttendanceStatus status,
            LocalDateTime dateFrom,
            LocalDateTime dateTo
    ) {
        return filterForAdmin(driveId, applicationId, studentId, status, dateFrom, dateTo, null);
    }

    public static Specification<Attendance> filterForAdmin(
            Long driveId,
            Long applicationId,
            Long studentId,
            AttendanceStatus status,
            LocalDateTime dateFrom,
            LocalDateTime dateTo,
            String branch
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (driveId != null) {
                predicates.add(cb.equal(root.get("application").get("drive").get("id"), driveId));
            }
            if (applicationId != null) {
                predicates.add(cb.equal(root.get("application").get("id"), applicationId));
            }
            if (studentId != null) {
                predicates.add(cb.equal(root.get("application").get("student").get("id"), studentId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("attendanceStatus"), status));
            }
            if (dateFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), dateFrom));
            }
            if (dateTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), dateTo));
            }
            if (branch != null && !branch.isBlank()) {
                predicates.add(cb.equal(
                        root.get("application").get("student").get("branch"),
                        branch.trim().toUpperCase(Locale.ROOT)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Attendance> forDrive(Long driveId, AttendanceStatus status) {
        return filterForAdmin(driveId, null, null, status, null, null, null);
    }

    public static Specification<Attendance> forDrive(Long driveId, AttendanceStatus status, String branch) {
        return filterForAdmin(driveId, null, null, status, null, null, branch);
    }

    public static Specification<Attendance> forStudent(Long studentId, Long driveId, AttendanceStatus status) {
        return filterForAdmin(driveId, null, studentId, status, null, null, null);
    }
}
