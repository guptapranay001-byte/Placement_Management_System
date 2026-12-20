package com.placement.placement.repository;

import com.placement.placement.entity.PlacementDrive;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.lang.Nullable;

import java.util.Optional;

public interface PlacementDriveRepository extends JpaRepository<PlacementDrive, Long>, JpaSpecificationExecutor<PlacementDrive> {

    @Override
    @EntityGraph(attributePaths = {"company"})
    Page<PlacementDrive> findAll(@Nullable Specification<PlacementDrive> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"company"})
    Optional<PlacementDrive> findDetailedById(Long id);
}
