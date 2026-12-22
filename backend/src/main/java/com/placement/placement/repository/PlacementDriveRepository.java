package com.placement.placement.repository;

import com.placement.placement.entity.PlacementDrive;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PlacementDriveRepository extends JpaRepository<PlacementDrive, Long>, JpaSpecificationExecutor<PlacementDrive> {

    @Override
    @EntityGraph(attributePaths = {"company"})
    Page<PlacementDrive> findAll(@Nullable Specification<PlacementDrive> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"company", "company.user"})
    Optional<PlacementDrive> findDetailedById(Long id);

    boolean existsByCompanyId(Long companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from PlacementDrive d where d.id = :driveId")
    Optional<PlacementDrive> lockById(@Param("driveId") Long driveId);

    @Query("""
            select d.id
              from PlacementDrive d
             where d.status = com.placement.placement.entity.DriveStatus.OPEN
               and d.applicationClosingDate < :now
             order by d.id asc
            """)
    List<Long> findExpiredOpenDriveIds(@Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update PlacementDrive d
               set d.status = com.placement.placement.entity.DriveStatus.CLOSED,
                   d.updatedAt = :now
             where d.status = com.placement.placement.entity.DriveStatus.OPEN
               and d.applicationClosingDate < :now
            """)
    int closeExpiredOpenDrives(@Param("now") LocalDateTime now);
}
