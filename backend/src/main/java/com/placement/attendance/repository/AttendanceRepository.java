package com.placement.attendance.repository;

import com.placement.application.entity.ApplicationStatus;
import com.placement.attendance.entity.Attendance;
import com.placement.attendance.entity.AttendanceStatus;
import jakarta.persistence.Tuple;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AttendanceRepository
        extends JpaRepository<Attendance, Long>, JpaSpecificationExecutor<Attendance>, AttendanceRepositoryCustom {

    @Override
    @EntityGraph(attributePaths = {
            "application",
            "application.student",
            "application.student.user",
            "application.student.academicRecord",
            "application.drive",
            "application.drive.company",
            "markedBy"
    })
    Page<Attendance> findAll(@Nullable Specification<Attendance> spec, Pageable pageable);

    @EntityGraph(attributePaths = {
            "application",
            "application.student",
            "application.student.user",
            "application.student.academicRecord",
            "application.drive",
            "application.drive.company",
            "markedBy"
    })
    Optional<Attendance> findDetailedById(Long id);

    boolean existsByApplicationId(Long applicationId);

    @Query("select att.application.id from Attendance att where att.application.id in :applicationIds")
    List<Long> findMarkedApplicationIds(@Param("applicationIds") Collection<Long> applicationIds);

    @Query("""
            select
                count(a.id),
                count(att.id),
                count(case when att.attendanceStatus = :present then 1 end),
                count(case when att.attendanceStatus = :absent then 1 end)
            from Application a
            left join Attendance att on att.application.id = a.id
            where a.drive.id = :driveId
              and a.status not in :excludedStatuses
              and (:branch is null or upper(a.student.branch) = :branch)
            """)
    Tuple fetchDriveAttendanceCounts(
            @Param("driveId") Long driveId,
            @Param("present") AttendanceStatus present,
            @Param("absent") AttendanceStatus absent,
            @Param("excludedStatuses") Collection<ApplicationStatus> excludedStatuses,
            @Param("branch") String branch
    );

    @Query("""
            select
                count(a.id),
                count(att.id),
                count(case when att.attendanceStatus = :present then 1 end),
                count(case when att.attendanceStatus = :absent then 1 end)
            from Application a
            left join Attendance att on att.application.id = a.id
            where a.student.id = :studentId
              and a.status not in :excludedStatuses
            """)
    Tuple fetchStudentAttendanceCounts(
            @Param("studentId") Long studentId,
            @Param("present") AttendanceStatus present,
            @Param("absent") AttendanceStatus absent,
            @Param("excludedStatuses") Collection<ApplicationStatus> excludedStatuses
    );
}
