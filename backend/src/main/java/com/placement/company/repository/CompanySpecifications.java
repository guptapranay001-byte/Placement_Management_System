package com.placement.company.repository;

import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reusable JPA Specifications for filtering company profiles in admin listings.
 */
public final class CompanySpecifications {

    private CompanySpecifications() {
    }

    public static Specification<Company> filterBy(
            String industry,
            String location,
            CompanySize companySize,
            CompanyVerificationStatus verificationStatus,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (industry != null && !industry.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("industry")), industry.trim().toLowerCase(Locale.ROOT)));
            }
            if (location != null && !location.isBlank()) {
                String locationPattern = "%" + location.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("location")), locationPattern));
            }
            if (companySize != null) {
                predicates.add(cb.equal(root.get("companySize"), companySize));
            }
            if (verificationStatus != null) {
                predicates.add(cb.equal(root.get("verificationStatus"), verificationStatus));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                Join<Object, Object> userJoin = root.join("user");
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("companyName")), pattern),
                        cb.like(cb.lower(root.get("industry")), pattern),
                        cb.like(cb.lower(root.get("location")), pattern),
                        cb.like(cb.lower(root.get("contactEmail")), pattern),
                        cb.like(cb.lower(root.get("recruiterInfo").get("name")), pattern),
                        cb.like(cb.lower(root.get("recruiterInfo").get("email")), pattern),
                        cb.like(cb.lower(userJoin.get("fullName")), pattern),
                        cb.like(cb.lower(userJoin.get("email")), pattern)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
