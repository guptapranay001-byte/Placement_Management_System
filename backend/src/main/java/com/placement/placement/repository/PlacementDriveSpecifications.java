package com.placement.placement.repository;

import com.placement.common.util.SearchLikeSupport;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reusable JPA Specifications for admin drive management and student open-drive browsing.
 */
public final class PlacementDriveSpecifications {

    private PlacementDriveSpecifications() {
    }

    public static Specification<PlacementDrive> filterForAdmin(
            Long companyId,
            DriveStatus status,
            WorkMode workMode,
            EmploymentType employmentType,
            String branch,
            Integer graduationYear,
            BigDecimal minCtcLpa,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (companyId != null) {
                predicates.add(cb.equal(root.get("company").get("id"), companyId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (minCtcLpa != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("ctcLpa"), minCtcLpa));
            }

            addCommonFilterPredicates(root, query, cb, predicates, workMode, employmentType, branch, graduationYear, search);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<PlacementDrive> filterOpenForStudents(
            LocalDateTime now,
            WorkMode workMode,
            EmploymentType employmentType,
            String branch,
            Integer graduationYear,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            predicates.add(cb.equal(root.get("status"), DriveStatus.OPEN));
            predicates.add(cb.equal(root.get("company").get("verificationStatus"), CompanyVerificationStatus.VERIFIED));
            predicates.add(cb.isTrue(root.get("company").get("user").get("enabled")));
            predicates.add(cb.lessThanOrEqualTo(root.get("applicationOpeningDate"), now));
            predicates.add(cb.greaterThanOrEqualTo(root.get("applicationClosingDate"), now));

            addCommonFilterPredicates(root, query, cb, predicates, workMode, employmentType, branch, graduationYear, search);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addCommonFilterPredicates(
            jakarta.persistence.criteria.Root<PlacementDrive> root,
            jakarta.persistence.criteria.CriteriaQuery<?> query,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            List<Predicate> predicates,
            WorkMode workMode,
            EmploymentType employmentType,
            String branch,
            Integer graduationYear,
            String search
    ) {
        if (workMode != null) {
            predicates.add(cb.equal(root.get("workMode"), workMode));
        }
        if (employmentType != null) {
            predicates.add(cb.equal(root.get("employmentType"), employmentType));
        }
        if (branch != null && !branch.isBlank()) {
            String normalizedBranch = branch.trim().toUpperCase(Locale.ROOT);
            Subquery<Integer> branchSubquery = query.subquery(Integer.class);
            Root<PlacementDrive> branchRoot = branchSubquery.correlate(root);
            Join<PlacementDrive, String> branchJoin = branchRoot.join("eligibleBranches");
            branchSubquery.select(cb.literal(1))
                    .where(cb.equal(branchJoin, normalizedBranch));
            predicates.add(cb.exists(branchSubquery));
        }
        if (graduationYear != null) {
            Subquery<Integer> yearSubquery = query.subquery(Integer.class);
            Root<PlacementDrive> yearRoot = yearSubquery.correlate(root);
            Join<PlacementDrive, Integer> yearJoin = yearRoot.join("eligibleGraduationYears");
            yearSubquery.select(cb.literal(1))
                    .where(cb.equal(yearJoin, graduationYear));
            predicates.add(cb.exists(yearSubquery));
        }
        String pattern = SearchLikeSupport.toContainsPattern(search);
        if (pattern != null) {
            predicates.add(cb.or(
                    SearchLikeSupport.likeIgnoreCase(cb, root.get("jobTitle"), pattern),
                    SearchLikeSupport.likeIgnoreCase(cb, root.get("jobLocation"), pattern),
                    SearchLikeSupport.likeIgnoreCase(cb, root.get("jobDescription"), pattern),
                    SearchLikeSupport.likeIgnoreCase(cb, root.get("company").get("companyName"), pattern)
            ));
        }
    }
}
