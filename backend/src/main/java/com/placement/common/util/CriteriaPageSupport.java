package com.placement.common.util;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Selection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.support.PageableExecutionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Shared Criteria API pagination helper for scalar DTO projections that reuse domain
 * {@link Specification} predicates and existing joins without triggering wide entity graphs.
 */
public final class CriteriaPageSupport {

    private CriteriaPageSupport() {
    }

    public static <E, D> Page<D> findProjectedPage(
            EntityManager entityManager,
            Class<E> entityClass,
            Specification<E> spec,
            Pageable pageable,
            SelectionBuilder<E> selectionBuilder,
            Function<Tuple, D> rowMapper
    ) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> tupleQuery = cb.createTupleQuery();
        Root<E> root = tupleQuery.from(entityClass);

        if (spec != null) {
            Predicate predicate = spec.toPredicate(root, tupleQuery, cb);
            if (predicate != null) {
                tupleQuery.where(predicate);
            }
        }

        tupleQuery.multiselect(selectionBuilder.build(root, cb));

        if (pageable != null && pageable.getSort().isSorted()) {
            List<Order> orders = toOrders(pageable.getSort(), root, cb);
            if (!orders.isEmpty()) {
                tupleQuery.orderBy(orders);
            }
        }

        TypedQuery<Tuple> dataQuery = entityManager.createQuery(tupleQuery);
        if (pageable != null && pageable.isPaged()) {
            dataQuery.setFirstResult(SortValidationUtil.validateOffset(pageable));
            dataQuery.setMaxResults(pageable.getPageSize());
        }

        List<D> content = dataQuery.getResultList().stream()
                .map(rowMapper)
                .toList();

        if (pageable == null || pageable.isUnpaged()) {
            return new PageImpl<>(content);
        }

        return PageableExecutionUtils.getPage(
                content,
                pageable,
                () -> executeCountQuery(entityManager, entityClass, spec)
        );
    }

    public static Join<Object, Object> getOrCreateJoin(From<?, ?> parent, String attributeName, JoinType joinType) {
        for (Join<?, ?> existing : parent.getJoins()) {
            if (existing.getAttribute() != null
                    && attributeName.equals(existing.getAttribute().getName())
                    && existing.getJoinType() == joinType) {
                @SuppressWarnings("unchecked")
                Join<Object, Object> cast = (Join<Object, Object>) existing;
                return cast;
            }
        }
        return parent.join(attributeName, joinType);
    }

    private static <E> long executeCountQuery(
            EntityManager entityManager,
            Class<E> entityClass,
            Specification<E> spec
    ) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<E> countRoot = countQuery.from(entityClass);

        if (spec != null) {
            Predicate predicate = spec.toPredicate(countRoot, countQuery, cb);
            if (predicate != null) {
                countQuery.where(predicate);
            }
        }

        countQuery.select(countQuery.isDistinct() ? cb.countDistinct(countRoot) : cb.count(countRoot));
        Long total = entityManager.createQuery(countQuery).getSingleResult();
        return total != null ? total : 0L;
    }

    private static List<Order> toOrders(Sort sort, Root<?> root, CriteriaBuilder cb) {
        List<Order> orders = new ArrayList<>();
        for (Sort.Order sortOrder : sort) {
            Expression<?> expr = resolveSortPath(root, sortOrder.getProperty());
            orders.add(sortOrder.isAscending() ? cb.asc(expr) : cb.desc(expr));
        }
        return orders;
    }

    private static Path<?> resolveSortPath(From<?, ?> root, String propertyPath) {
        String[] segments = propertyPath.split("\\.");
        From<?, ?> currentFrom = root;
        for (int i = 0; i < segments.length - 1; i++) {
            currentFrom = getOrCreateJoin(currentFrom, segments[i], JoinType.INNER);
        }
        return currentFrom.get(segments[segments.length - 1]);
    }

    @FunctionalInterface
    public interface SelectionBuilder<E> {
        List<Selection<?>> build(Root<E> root, CriteriaBuilder cb);
    }
}
