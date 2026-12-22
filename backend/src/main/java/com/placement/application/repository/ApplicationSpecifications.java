package com.placement.application.repository;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.common.util.SearchLikeSupport;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reusable JPA Specifications for student, admin, and company-scoped application queries.
 */
public final class ApplicationSpecifications {

    private ApplicationSpecifications() {
    }

    public static Specification<Application> filterForStudent(
            Long studentId,
            ApplicationStatus status,
            Long driveId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("student").get("id"), studentId));
            if (driveId != null) {
                predicates.add(cb.equal(root.get("drive").get("id"), driveId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Application> filterForAdmin(
            Long driveId,
            Long studentId,
            Long companyId,
            ApplicationStatus status,
            String branch,
            Integer graduationYear,
            LocalDateTime appliedFrom,
            LocalDateTime appliedTo,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (studentId != null) {
                predicates.add(cb.equal(root.get("student").get("id"), studentId));
            }
            if (companyId != null) {
                predicates.add(cb.equal(root.get("drive").get("company").get("id"), companyId));
            }
            addCommonFilterPredicates(
                    root, cb, predicates, driveId, status, branch, graduationYear, appliedFrom, appliedTo, search
            );
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Application> filterForCompany(
            Long companyId,
            Long driveId,
            ApplicationStatus status,
            String branch,
            Integer graduationYear,
            LocalDateTime appliedFrom,
            LocalDateTime appliedTo,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("drive").get("company").get("id"), companyId));
            addCommonFilterPredicates(
                    root, cb, predicates, driveId, status, branch, graduationYear, appliedFrom, appliedTo, search
            );
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addCommonFilterPredicates(
            Root<Application> root,
            CriteriaBuilder cb,
            List<Predicate> predicates,
            Long driveId,
            ApplicationStatus status,
            String branch,
            Integer graduationYear,
            LocalDateTime appliedFrom,
            LocalDateTime appliedTo,
            String search
    ) {
        if (driveId != null) {
            predicates.add(cb.equal(root.get("drive").get("id"), driveId));
        }
        if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
        }
        if (branch != null && !branch.isBlank()) {
            predicates.add(cb.equal(
                    root.get("student").get("branch"),
                    branch.trim().toUpperCase(Locale.ROOT)
            ));
        }
        if (graduationYear != null) {
            predicates.add(cb.equal(root.get("student").get("graduationYear"), graduationYear));
        }
        if (appliedFrom != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("appliedAt"), appliedFrom));
        }
        if (appliedTo != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("appliedAt"), appliedTo));
        }
        String pattern = SearchLikeSupport.toContainsPattern(search);
        if (pattern != null) {
            Join<Object, Object> studentJoin = root.join("student");
            Join<Object, Object> userJoin = studentJoin.join("user");
            predicates.add(cb.or(
                    SearchLikeSupport.likeIgnoreCase(cb, userJoin.get("fullName"), pattern),
                    SearchLikeSupport.likeIgnoreCase(cb, userJoin.get("email"), pattern),
                    SearchLikeSupport.likeIgnoreCase(cb, studentJoin.get("enrollmentNumber"), pattern)
            ));
        }
    }
}
