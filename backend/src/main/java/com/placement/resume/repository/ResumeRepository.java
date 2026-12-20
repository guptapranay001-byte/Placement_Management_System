package com.placement.resume.repository;

import com.placement.resume.entity.Resume;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ResumeRepository extends JpaRepository<Resume, Long> {

    Optional<Resume> findByStudentIdAndActiveTrue(Long studentId);

    List<Resume> findAllByStudentIdOrderByVersionNumberDesc(Long studentId);

    @EntityGraph(attributePaths = {"student"})
    Optional<Resume> findDetailedById(Long id);

    @Query("select coalesce(max(r.versionNumber), 0) from Resume r where r.student.id = :studentId")
    int findMaxVersionNumberByStudentId(@Param("studentId") Long studentId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Resume r set r.active = false where r.student.id = :studentId and r.active = true")
    int deactivateActiveByStudentId(@Param("studentId") Long studentId);

    boolean existsByStudentIdAndActiveTrue(Long studentId);
}
