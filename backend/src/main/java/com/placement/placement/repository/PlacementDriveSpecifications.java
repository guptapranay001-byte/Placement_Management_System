package com.placement.placement.repository;

import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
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
            query.distinct(true);
            Join<PlacementDrive, String> branchJoin = root.join("eligibleBranches");
            predicates.add(cb.equal(cb.lower(branchJoin), branch.trim().toLowerCase(Locale.ROOT)));
        }
        if (graduationYear != null) {
            query.distinct(true);
            Join<PlacementDrive, Integer> yearJoin = root.join("eligibleGraduationYears");
            predicates.add(cb.equal(yearJoin, graduationYear));
        }
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            Join<Object, Object> companyJoin = root.join("company");
            predicates.add(cb.or(
                    cb.like(cb.lower(root.get("jobTitle")), pattern),
                    cb.like(cb.lower(root.get("jobLocation")), pattern),
                    cb.like(cb.lower(root.get("jobDescription")), pattern),
                    cb.like(cb.lower(companyJoin.get("companyName")), pattern)
            ));
        }
    }
}
