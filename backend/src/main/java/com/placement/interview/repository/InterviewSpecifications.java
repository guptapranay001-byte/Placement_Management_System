package com.placement.interview.repository;

import com.placement.common.util.SearchLikeSupport;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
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
 * Reusable JPA Specifications for student, admin, and company-scoped interview filtering.
 */
public final class InterviewSpecifications {

    private InterviewSpecifications() {
    }

    public static Specification<Interview> filterForStudent(
            Long studentId,
            InterviewStatus status,
            InterviewType interviewType,
            InterviewMode interviewMode
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("application").get("student").get("id"), studentId));
            addCommonFilterPredicates(
                    root, cb, predicates, null, null, status, interviewType, interviewMode, null, null, null
            );
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Interview> filterForAdmin(
            Long applicationId,
            Long studentId,
            Long driveId,
            Long companyId,
            InterviewStatus status,
            InterviewType interviewType,
            InterviewMode interviewMode,
            LocalDateTime scheduledFrom,
            LocalDateTime scheduledTo,
            String search,
            String branch
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (studentId != null) {
                predicates.add(cb.equal(root.get("application").get("student").get("id"), studentId));
            }
            if (companyId != null) {
                predicates.add(cb.equal(root.get("application").get("drive").get("company").get("id"), companyId));
            }
            if (branch != null && !branch.isBlank()) {
                predicates.add(cb.equal(
                        root.get("application").get("student").get("branch"),
                        branch.trim().toUpperCase(Locale.ROOT)
                ));
            }
            addCommonFilterPredicates(
                    root, cb, predicates, applicationId, driveId, status, interviewType, interviewMode,
                    scheduledFrom, scheduledTo, search
            );
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Interview> filterForCompany(
            Long companyId,
            Long applicationId,
            Long driveId,
            InterviewStatus status,
            InterviewType interviewType,
            InterviewMode interviewMode,
            LocalDateTime scheduledFrom,
            LocalDateTime scheduledTo,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("application").get("drive").get("company").get("id"), companyId));
            addCommonFilterPredicates(
                    root, cb, predicates, applicationId, driveId, status, interviewType, interviewMode,
                    scheduledFrom, scheduledTo, search
            );
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addCommonFilterPredicates(
            Root<Interview> root,
            CriteriaBuilder cb,
            List<Predicate> predicates,
            Long applicationId,
            Long driveId,
            InterviewStatus status,
            InterviewType interviewType,
            InterviewMode interviewMode,
            LocalDateTime scheduledFrom,
            LocalDateTime scheduledTo,
            String search
    ) {
        if (applicationId != null) {
            predicates.add(cb.equal(root.get("application").get("id"), applicationId));
        }
        if (driveId != null) {
            predicates.add(cb.equal(root.get("application").get("drive").get("id"), driveId));
        }
        if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
        }
        if (interviewType != null) {
            predicates.add(cb.equal(root.get("interviewType"), interviewType));
        }
        if (interviewMode != null) {
            predicates.add(cb.equal(root.get("interviewMode"), interviewMode));
        }
        if (scheduledFrom != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("scheduledAt"), scheduledFrom));
        }
        if (scheduledTo != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("scheduledAt"), scheduledTo));
        }
        String pattern = SearchLikeSupport.toContainsPattern(search);
        if (pattern != null) {
            Join<Object, Object> applicationJoin = root.join("application");
            Join<Object, Object> studentJoin = applicationJoin.join("student");
            Join<Object, Object> userJoin = studentJoin.join("user");
            predicates.add(cb.or(
                    SearchLikeSupport.likeIgnoreCase(cb, userJoin.get("fullName"), pattern),
                    SearchLikeSupport.likeIgnoreCase(cb, userJoin.get("email"), pattern),
                    SearchLikeSupport.likeIgnoreCase(cb, studentJoin.get("enrollmentNumber"), pattern)
            ));
        }
    }
}
