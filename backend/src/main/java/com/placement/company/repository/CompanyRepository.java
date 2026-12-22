package com.placement.company.repository;

import com.placement.auth.entity.User;
import com.placement.company.entity.Company;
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

import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long>, JpaSpecificationExecutor<Company> {

    @Override
    @EntityGraph(attributePaths = {"user"})
    Page<Company> findAll(@Nullable Specification<Company> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"user"})
    Optional<Company> findDetailedByUserId(Long userId);

    @EntityGraph(attributePaths = {"user"})
    Optional<Company> findDetailedById(Long id);

    @Query("select c.user.id from Company c where c.id = :companyId")
    Optional<Long> findUserIdByCompanyId(@Param("companyId") Long companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Company c where c.id = :id")
    Optional<Company> findByIdForUpdate(@Param("id") Long id);

    boolean existsByUserId(Long userId);

    boolean existsByCompanyNameIgnoreCase(String companyName);

    boolean existsByCompanyNameIgnoreCaseAndIdNot(String companyName, Long id);

    @Query(
            value = """
                    select u from User u
                    where u.role = com.placement.auth.entity.UserRole.COMPANY
                      and u.enabled = true
                      and not exists (select 1 from Company c where c.user.id = u.id)
                      and (:searchPattern is null
                           or lower(u.fullName) like :searchPattern escape '\\'
                           or lower(u.email) like :searchPattern escape '\\')
                    """,
            countQuery = """
                    select count(u) from User u
                    where u.role = com.placement.auth.entity.UserRole.COMPANY
                      and u.enabled = true
                      and not exists (select 1 from Company c where c.user.id = u.id)
                      and (:searchPattern is null
                           or lower(u.fullName) like :searchPattern escape '\\'
                           or lower(u.email) like :searchPattern escape '\\')
                    """
    )
    Page<User> findUnprofiledCompanyUsers(
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );
}
