package com.placement.offer.repository;

import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.placement.entity.EmploymentType;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reusable JPA Specifications for student, admin, and company-scoped offer queries
 * with expiry-aware status filtering.
 */
public final class OfferSpecifications {

    private OfferSpecifications() {
    }

    public static Specification<Offer> filterForStudent(
            Long studentId,
            OfferStatus status,
            LocalDateTime referenceTime
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("application").get("student").get("id"), studentId));
            predicates.add(cb.notEqual(root.get("status"), OfferStatus.DRAFT));
            if (status != null) {
                addEffectiveStatusPredicate(root, cb, predicates, status, referenceTime);
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Offer> filterForAdmin(
            Long studentId,
            Long companyId,
            Long driveId,
            OfferStatus status,
            EmploymentType employmentType,
            BigDecimal minCtcLpa,
            BigDecimal maxCtcLpa,
            LocalDateTime releaseFrom,
            LocalDateTime releaseTo,
            LocalDateTime expiryFrom,
            LocalDateTime expiryTo,
            String search,
            LocalDateTime referenceTime
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (studentId != null) {
                predicates.add(cb.equal(root.get("application").get("student").get("id"), studentId));
            }
            if (companyId != null) {
                predicates.add(cb.equal(root.get("application").get("drive").get("company").get("id"), companyId));
            }
            addCommonPredicates(
                    root, cb, predicates, driveId, status, employmentType, minCtcLpa, maxCtcLpa,
                    releaseFrom, releaseTo, expiryFrom, expiryTo, search, referenceTime
            );
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Offer> filterForCompany(
            Long companyId,
            Long driveId,
            OfferStatus status,
            EmploymentType employmentType,
            BigDecimal minCtcLpa,
            BigDecimal maxCtcLpa,
            LocalDateTime releaseFrom,
            LocalDateTime releaseTo,
            LocalDateTime expiryFrom,
            LocalDateTime expiryTo,
            String search,
            LocalDateTime referenceTime
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("application").get("drive").get("company").get("id"), companyId));
            addCommonPredicates(
                    root, cb, predicates, driveId, status, employmentType, minCtcLpa, maxCtcLpa,
                    releaseFrom, releaseTo, expiryFrom, expiryTo, search, referenceTime
            );
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addCommonPredicates(
            Root<Offer> root,
            CriteriaBuilder cb,
            List<Predicate> predicates,
            Long driveId,
            OfferStatus status,
            EmploymentType employmentType,
            BigDecimal minCtcLpa,
            BigDecimal maxCtcLpa,
            LocalDateTime releaseFrom,
            LocalDateTime releaseTo,
            LocalDateTime expiryFrom,
            LocalDateTime expiryTo,
            String search,
            LocalDateTime referenceTime
    ) {
        if (driveId != null) {
            predicates.add(cb.equal(root.get("application").get("drive").get("id"), driveId));
        }
        if (status != null) {
            addEffectiveStatusPredicate(root, cb, predicates, status, referenceTime);
        }
        if (employmentType != null) {
            predicates.add(cb.equal(root.get("employmentType"), employmentType));
        }
        if (minCtcLpa != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("ctcLpa"), minCtcLpa));
        }
        if (maxCtcLpa != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("ctcLpa"), maxCtcLpa));
        }
        if (releaseFrom != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("offerReleaseDate"), releaseFrom));
        }
        if (releaseTo != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("offerReleaseDate"), releaseTo));
        }
        if (expiryFrom != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("offerExpiryDate"), expiryFrom));
        }
        if (expiryTo != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("offerExpiryDate"), expiryTo));
        }
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            Join<Object, Object> appJoin = root.join("application");
            Join<Object, Object> studentJoin = appJoin.join("student");
            Join<Object, Object> userJoin = studentJoin.join("user");
            predicates.add(cb.or(
                    cb.like(cb.lower(userJoin.get("fullName")), pattern),
                    cb.like(cb.lower(userJoin.get("email")), pattern),
                    cb.like(cb.lower(studentJoin.get("enrollmentNumber")), pattern),
                    cb.like(cb.lower(root.get("jobTitle")), pattern)
            ));
        }
    }

    private static void addEffectiveStatusPredicate(
            Root<Offer> root,
            CriteriaBuilder cb,
            List<Predicate> predicates,
            OfferStatus status,
            LocalDateTime referenceTime
    ) {
        if (referenceTime != null && status == OfferStatus.PENDING) {
            predicates.add(cb.and(
                    cb.equal(root.get("status"), OfferStatus.PENDING),
                    cb.greaterThan(root.get("offerExpiryDate"), referenceTime)
            ));
            return;
        }
        if (referenceTime != null && status == OfferStatus.EXPIRED) {
            predicates.add(cb.or(
                    cb.equal(root.get("status"), OfferStatus.EXPIRED),
                    cb.and(
                            cb.equal(root.get("status"), OfferStatus.PENDING),
                            cb.lessThanOrEqualTo(root.get("offerExpiryDate"), referenceTime)
                    )
            ));
            return;
        }
        predicates.add(cb.equal(root.get("status"), status));
    }
}
