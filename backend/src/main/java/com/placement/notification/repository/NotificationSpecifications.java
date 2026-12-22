package com.placement.notification.repository;

import com.placement.auth.entity.UserRole;
import com.placement.common.util.SearchLikeSupport;
import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationType;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reusable JPA Specifications for authenticated user notification feeds and admin audit views.
 */
public final class NotificationSpecifications {

    private NotificationSpecifications() {
    }

    public static Specification<Notification> filterForUser(
            Long recipientUserId,
            NotificationType notificationType,
            Boolean isRead,
            LocalDateTime dateFrom,
            LocalDateTime dateTo,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("recipientUser").get("id"), recipientUserId));
            addCommonPredicates(root, cb, predicates, notificationType, isRead, dateFrom, dateTo);
            String pattern = SearchLikeSupport.toContainsPattern(search);
            if (pattern != null) {
                predicates.add(cb.or(
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("title"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("message"), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Notification> filterForAdmin(
            Long recipientUserId,
            UserRole recipientRole,
            NotificationType notificationType,
            Boolean isRead,
            LocalDateTime dateFrom,
            LocalDateTime dateTo,
            String search
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            Join<Object, Object> recipientJoin = root.join("recipientUser", JoinType.INNER);
            if (recipientUserId != null) {
                predicates.add(cb.equal(recipientJoin.get("id"), recipientUserId));
            }
            if (recipientRole != null) {
                predicates.add(cb.equal(recipientJoin.get("role"), recipientRole));
            }
            addCommonPredicates(root, cb, predicates, notificationType, isRead, dateFrom, dateTo);
            String pattern = SearchLikeSupport.toContainsPattern(search);
            if (pattern != null) {
                predicates.add(cb.or(
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("title"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, root.get("message"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, recipientJoin.get("fullName"), pattern),
                        SearchLikeSupport.likeIgnoreCase(cb, recipientJoin.get("email"), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addCommonPredicates(
            Root<Notification> root,
            CriteriaBuilder cb,
            List<Predicate> predicates,
            NotificationType notificationType,
            Boolean isRead,
            LocalDateTime dateFrom,
            LocalDateTime dateTo
    ) {
        if (notificationType != null) {
            predicates.add(cb.equal(root.get("notificationType"), notificationType));
        }
        if (isRead != null) {
            predicates.add(cb.equal(root.get("read"), isRead));
        }
        if (dateFrom != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), dateFrom));
        }
        if (dateTo != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), dateTo));
        }
    }
}
