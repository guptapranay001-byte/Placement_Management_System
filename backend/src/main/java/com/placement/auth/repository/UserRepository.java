package com.placement.auth.repository;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    Optional<User> findByGoogleSubjectId(String googleSubjectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.googleSubjectId = :googleSubjectId")
    Optional<User> findByGoogleSubjectIdForUpdate(@Param("googleSubjectId") String googleSubjectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    boolean existsByRole(UserRole role);

    long countByRoleAndEnabledTrueAndIdNot(UserRole role, Long id);

    List<User> findByRoleInAndEnabledTrue(Collection<UserRole> roles);

    List<User> findByRoleAndBranchAndEnabledTrue(UserRole role, DepartmentBranch branch);

    @Query("""
            select u from User u
            where u.enabled = true
              and ((u.role = com.placement.auth.entity.UserRole.SUPER_ADMIN and u.branch is null)
                   or (u.role = com.placement.auth.entity.UserRole.BRANCH_ADMIN
                       and u.branch in :branches))
            """)
    List<User> findEnabledAdminsForBranches(@Param("branches") Collection<DepartmentBranch> branches);
}
