package com.placement.student.repository;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.student.entity.Student;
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

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentRepository
        extends JpaRepository<Student, Long>, JpaSpecificationExecutor<Student>, StudentRepositoryCustom {

    @Override
    @EntityGraph(attributePaths = {"user", "academicRecord"})
    Page<Student> findAll(@Nullable Specification<Student> spec, Pageable pageable);

    Optional<Student> findByUserId(Long userId);

    @Query("select s.id from Student s where s.user.id = :userId")
    Optional<Long> findIdByUserId(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.id = :id")
    Optional<Student> findByIdForUpdate(@Param("id") Long id);

    @Query("select s.user.id from Student s where s.id = :studentId")
    Optional<Long> findUserIdByStudentId(@Param("studentId") Long studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.user.id = :userId")
    Optional<Student> findByUserIdForUpdate(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"user", "academicRecord"})
    Optional<Student> findDetailedByUserId(Long userId);

    @EntityGraph(attributePaths = {"user", "academicRecord"})
    Optional<Student> findDetailedById(Long id);

    boolean existsByUserId(Long userId);

    boolean existsByEnrollmentNumberIgnoreCase(String enrollmentNumber);

    boolean existsByEnrollmentNumberIgnoreCaseAndIdNot(String enrollmentNumber, Long id);

    @Query("""
            select s from Student s
            join fetch s.user u
            where u.enabled = true
              and u.role = com.placement.auth.entity.UserRole.STUDENT
              and s.verificationStatus = com.placement.student.entity.VerificationStatus.VERIFIED
              and s.placementStatus = com.placement.student.entity.PlacementStatus.UNPLACED
              and s.cgpa >= :minCgpa
              and s.activeBacklogs <= :maxActiveBacklogs
              and (:filterByYear = false or s.graduationYear in :graduationYears)
            """)
    List<Student> findEligibleCandidatesForDrive(
            @Param("minCgpa") BigDecimal minCgpa,
            @Param("maxActiveBacklogs") Integer maxActiveBacklogs,
            @Param("filterByYear") boolean filterByYear,
            @Param("graduationYears") Collection<Integer> graduationYears
    );

    @Query(
            value = """
                    select u from User u
                    where u.role = com.placement.auth.entity.UserRole.STUDENT
                      and u.enabled = true
                      and not exists (select 1 from Student s where s.user.id = u.id)
                      and (:branch is null or u.branch = :branch)
                      and (:searchPattern is null
                           or lower(u.fullName) like :searchPattern escape '\\'
                           or lower(u.email) like :searchPattern escape '\\')
                    """,
            countQuery = """
                    select count(u) from User u
                    where u.role = com.placement.auth.entity.UserRole.STUDENT
                      and u.enabled = true
                      and not exists (select 1 from Student s where s.user.id = u.id)
                      and (:branch is null or u.branch = :branch)
                      and (:searchPattern is null
                           or lower(u.fullName) like :searchPattern escape '\\'
                           or lower(u.email) like :searchPattern escape '\\')
                    """
    )
    Page<User> findUnprofiledStudentUsers(
            @Param("branch") DepartmentBranch branch,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );
}
