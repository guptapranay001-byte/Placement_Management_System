package com.placement.admin.repository;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.util.SearchLikeSupport;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Reusable JPA Specifications for listing and filtering SUPER_ADMIN and BRANCH_ADMIN accounts.
 */
public final class AdminUserSpecifications {

    private AdminUserSpecifications() {
    }

    public static Specification<User> filterAdmins(
            UserRole role,
            DepartmentBranch branch,
            Boolean enabled,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("role").in(UserRole.SUPER_ADMIN, UserRole.BRANCH_ADMIN));

            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (branch != null) {
                predicates.add(cb.equal(root.get("branch"), branch));
            }
            if (enabled != null) {
                predicates.add(cb.equal(root.get("enabled"), enabled));
            }
            String pattern = SearchLikeSupport.toContainsPattern(search);
            if (pattern != null) {
                predicates.add(cb.or(
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("fullName"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("email"), pattern)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
