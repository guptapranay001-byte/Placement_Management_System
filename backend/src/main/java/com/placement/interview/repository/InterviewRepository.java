package com.placement.interview.repository;

import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InterviewRepository
        extends JpaRepository<Interview, Long>, JpaSpecificationExecutor<Interview>, InterviewRepositoryCustom {

    @Override
    @EntityGraph(attributePaths = {
            "application",
            "application.student",
            "application.student.user",
            "application.student.academicRecord",
            "application.drive",
            "application.drive.company"
    })
    Page<Interview> findAll(@Nullable Specification<Interview> spec, Pageable pageable);

    @EntityGraph(attributePaths = {
            "application",
            "application.student",
            "application.student.user",
            "application.student.academicRecord",
            "application.drive",
            "application.drive.company"
    })
    Optional<Interview> findDetailedById(Long id);

    @Query("select i.application.student.id from Interview i where i.id = :interviewId")
    Optional<Long> findStudentIdByInterviewId(@Param("interviewId") Long interviewId);

    @Query("""
            select i.id from Interview i
             where i.application.drive.id = :driveId
               and i.status in :statuses
             order by i.id asc
            """)
    List<Long> findIdsByDriveIdAndStatusIn(
            @Param("driveId") Long driveId,
            @Param("statuses") Collection<InterviewStatus> statuses
    );

    @Query("""
            select distinct i.application.student.id from Interview i
             where i.application.drive.id = :driveId
               and i.status in :statuses
            """)
    List<Long> findStudentIdsByDriveIdAndStatusIn(
            @Param("driveId") Long driveId,
            @Param("statuses") Collection<InterviewStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Interview i where i.id = :interviewId")
    Optional<Interview> lockById(@Param("interviewId") Long interviewId);

    @Query("""
            select count(i) > 0 from Interview i
            where i.application.id = :applicationId
              and i.roundNumber = :roundNumber
              and i.status in :blockingStatuses
              and (:excludeId is null or i.id <> :excludeId)
            """)
    boolean existsDuplicateRound(
            @Param("applicationId") Long applicationId,
            @Param("roundNumber") Integer roundNumber,
            @Param("blockingStatuses") Collection<InterviewStatus> blockingStatuses,
            @Param("excludeId") Long excludeId
    );

    @Query("""
            select i from Interview i
            join fetch i.application a
            join fetch a.drive d
            where a.student.id = :studentId
              and i.status in :activeStatuses
              and (:excludeId is null or i.id <> :excludeId)
            """)
    List<Interview> findActiveInterviewsForStudent(
            @Param("studentId") Long studentId,
            @Param("activeStatuses") Collection<InterviewStatus> activeStatuses,
            @Param("excludeId") Long excludeId
    );
}
