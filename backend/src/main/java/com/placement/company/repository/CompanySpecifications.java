package com.placement.company.repository;

import com.placement.common.util.SearchLikeSupport;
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
            String locationPattern = SearchLikeSupport.toContainsPattern(location);
            if (locationPattern != null) {
                predicates.add(SearchLikeSupport.likeIgnoreCase(cb, root.get("location"), locationPattern));
            }
            if (companySize != null) {
                predicates.add(cb.equal(root.get("companySize"), companySize));
            }
            if (verificationStatus != null) {
                predicates.add(cb.equal(root.get("verificationStatus"), verificationStatus));
            }
            String pattern = SearchLikeSupport.toContainsPattern(search);
            if (pattern != null) {
                Join<Object, Object> userJoin = root.join("user");
                predicates.add(cb.or(
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("companyName"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("industry"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("location"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("contactEmail"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("recruiterInfo").get("name"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("recruiterInfo").get("email"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, userJoin.get("fullName"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, userJoin.get("email"), pattern)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
