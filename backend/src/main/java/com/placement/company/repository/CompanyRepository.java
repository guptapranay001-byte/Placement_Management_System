package com.placement.company.repository;

import com.placement.auth.entity.User;
import com.placement.company.entity.Company;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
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

    boolean existsByUserId(Long userId);

    boolean existsByCompanyNameIgnoreCase(String companyName);

    boolean existsByCompanyNameIgnoreCaseAndIdNot(String companyName, Long id);

    @Query(
            value = """
                    select u from User u
                    where u.role = com.placement.auth.entity.UserRole.COMPANY
                      and not exists (select 1 from Company c where c.user.id = u.id)
                      and (:searchPattern is null
                           or lower(u.fullName) like :searchPattern
                           or lower(u.email) like :searchPattern)
                    """,
            countQuery = """
                    select count(u) from User u
                    where u.role = com.placement.auth.entity.UserRole.COMPANY
                      and not exists (select 1 from Company c where c.user.id = u.id)
                      and (:searchPattern is null
                           or lower(u.fullName) like :searchPattern
                           or lower(u.email) like :searchPattern)
                    """
    )
    Page<User> findUnprofiledCompanyUsers(
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );
}
