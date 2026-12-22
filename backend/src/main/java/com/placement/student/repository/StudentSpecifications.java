package com.placement.student.repository;

import com.placement.common.util.SearchLikeSupport;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reusable JPA Specifications for filtering student records in admin queries.
 */
public final class StudentSpecifications {

    private StudentSpecifications() {
    }

    public static Specification<Student> filterBy(
            String branch,
            Integer graduationYear,
            BigDecimal minCgpa,
            Integer maxBacklogs,
            VerificationStatus verificationStatus,
            PlacementStatus placementStatus,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (branch != null && !branch.isBlank()) {
                predicates.add(cb.equal(root.get("branch"), branch.trim().toUpperCase(Locale.ROOT)));
            }
            if (graduationYear != null) {
                predicates.add(cb.equal(root.get("graduationYear"), graduationYear));
            }
            if (minCgpa != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("cgpa"), minCgpa));
            }
            if (maxBacklogs != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("activeBacklogs"), maxBacklogs));
            }
            if (verificationStatus != null) {
                predicates.add(cb.equal(root.get("verificationStatus"), verificationStatus));
            }
            if (placementStatus != null) {
                predicates.add(cb.equal(root.get("placementStatus"), placementStatus));
            }
            String pattern = SearchLikeSupport.toContainsPattern(search);
            if (pattern != null) {
                Join<Object, Object> userJoin = root.join("user");
                predicates.add(cb.or(
                        SearchLikeSupport.likeIgnoreCase(cb, userJoin.get("fullName"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, userJoin.get("email"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("enrollmentNumber"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("collegeName"), pattern)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
