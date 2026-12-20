package com.placement.admin.repository;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
            if (StringUtils.hasText(search)) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
