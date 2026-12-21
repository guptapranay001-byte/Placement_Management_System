package com.placement.application.repository;

import com.placement.application.entity.Application;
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

public interface ApplicationRepository
        extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application>, ApplicationRepositoryCustom {

    @Override
    @EntityGraph(attributePaths = {"student", "student.user", "student.academicRecord", "drive", "drive.company", "resume"})
    Page<Application> findAll(@Nullable Specification<Application> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"student", "student.user", "student.academicRecord", "drive", "drive.company", "resume"})
    Optional<Application> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"student", "student.user", "student.academicRecord", "drive", "drive.company", "resume"})
    List<Application> findDetailedByIdIn(Collection<Long> ids);

    boolean existsByStudentIdAndDriveId(Long studentId, Long driveId);

    boolean existsByStudentId(Long studentId);

    boolean existsByDriveId(Long driveId);

    @Query("select a.student.id from Application a where a.id = :applicationId")
    Optional<Long> findStudentIdById(@Param("applicationId") Long applicationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Application a where a.id = :applicationId")
    Optional<Application> lockById(@Param("applicationId") Long applicationId);
}
