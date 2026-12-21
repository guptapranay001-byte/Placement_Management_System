package com.placement.dashboard.repository;

import com.placement.application.entity.ApplicationStatus;
import com.placement.common.exception.BadRequestException;
import com.placement.dashboard.dto.AnalyticsFilter;
import com.placement.dashboard.dto.ApplicationAnalyticsResponse.BranchBreakdown;
import com.placement.dashboard.dto.ApplicationAnalyticsResponse.CompanyBreakdown;
import com.placement.interview.entity.InterviewStatus;
import com.placement.offer.entity.OfferStatus;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.VerificationStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.*;

/**
 * Filtered JPQL aggregate queries for admin placement, company, package, recruitment-trend,
 * and application analytics endpoints (MySQL 8.4 and H2 compatible).
 */
@Repository
public class AnalyticsQueryRepository {

    @PersistenceContext
    private EntityManager entityManager;

    // --- Placement Analytics ---

    public StudentPlacementTotals fetchStudentPlacementTotals(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select
                    count(s.id),
                    count(case when (s.verificationStatus = :verified and s.placementStatus <> :optedOut)
                                 or s.placementStatus = :placed then 1 end),
                    count(case when s.placementStatus = :placed then 1 end),
                    count(case when s.placementStatus = :unplaced then 1 end),
                    count(case when s.placementStatus = :optedOut then 1 end)
                from Student s
                where 1=1
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("verified", VerificationStatus.VERIFIED);
        params.put("placed", PlacementStatus.PLACED);
        params.put("unplaced", PlacementStatus.UNPLACED);
        params.put("optedOut", PlacementStatus.OPTED_OUT);
        appendStudentCohortPredicates(jpql, params, filter, "s", true);

        Tuple t = executeTupleQuery(jpql.toString(), params).getFirst();
        return new StudentPlacementTotals(
                toLong(t.get(0)),
                toLong(t.get(1)),
                toLong(t.get(2)),
                toLong(t.get(3)),
                toLong(t.get(4))
        );
    }

    public List<GroupedPlacementRow<String>> fetchPlacementGroupedByBranch(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select
                    s.branch,
                    count(s.id),
                    count(case when (s.verificationStatus = :verified and s.placementStatus <> :optedOut)
                                 or s.placementStatus = :placed then 1 end),
                    count(case when s.placementStatus = :placed then 1 end),
                    count(case when s.placementStatus = :unplaced then 1 end),
                    count(case when s.placementStatus = :optedOut then 1 end)
                from Student s
                where 1=1
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("verified", VerificationStatus.VERIFIED);
        params.put("placed", PlacementStatus.PLACED);
        params.put("unplaced", PlacementStatus.UNPLACED);
        params.put("optedOut", PlacementStatus.OPTED_OUT);
        appendStudentCohortPredicates(jpql, params, filter, "s", true);
        jpql.append(" group by s.branch order by s.branch asc");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> new GroupedPlacementRow<>(
                        t.get(0, String.class),
                        toLong(t.get(1)),
                        toLong(t.get(2)),
                        toLong(t.get(3)),
                        toLong(t.get(4)),
                        toLong(t.get(5))
                ))
                .toList();
    }

    public List<GroupedPlacementRow<Integer>> fetchPlacementGroupedByGraduationYear(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select
                    s.graduationYear,
                    count(s.id),
                    count(case when (s.verificationStatus = :verified and s.placementStatus <> :optedOut)
                                 or s.placementStatus = :placed then 1 end),
                    count(case when s.placementStatus = :placed then 1 end),
                    count(case when s.placementStatus = :unplaced then 1 end),
                    count(case when s.placementStatus = :optedOut then 1 end)
                from Student s
                where 1=1
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("verified", VerificationStatus.VERIFIED);
        params.put("placed", PlacementStatus.PLACED);
        params.put("unplaced", PlacementStatus.UNPLACED);
        params.put("optedOut", PlacementStatus.OPTED_OUT);
        appendStudentCohortPredicates(jpql, params, filter, "s", true);
        jpql.append(" group by s.graduationYear order by s.graduationYear asc");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> new GroupedPlacementRow<>(
                        t.get(0, Integer.class),
                        toLong(t.get(1)),
                        toLong(t.get(2)),
                        toLong(t.get(3)),
                        toLong(t.get(4)),
                        toLong(t.get(5))
                ))
                .toList();
    }

    // --- Company Analytics ---

    public Page<CompanyHeaderRow> fetchFilteredCompanyPage(AnalyticsFilter filter, Pageable pageable) {
        StringBuilder whereClause = new StringBuilder(" where 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();
        if (filter.companyId() != null) {
            whereClause.append(" and c.id = :companyId ");
            params.put("companyId", filter.companyId());
        }
        if (filter.driveId() != null) {
            whereClause.append(" and exists (select 1 from PlacementDrive pd where pd.company.id = c.id and pd.id = :driveId) ");
            params.put("driveId", filter.driveId());
        }

        String countJpql = "select count(c.id) from Company c " + whereClause;
        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        params.forEach(countQuery::setParameter);
        long total = Optional.ofNullable(countQuery.getSingleResult()).orElse(0L);
        if (total == 0L) {
            return new PageImpl<>(List.of(), pageable, 0L);
        }

        String orderBy = resolveCompanyOrderBy(pageable.getSort());
        String dataJpql = "select c.id, c.companyName from Company c " + whereClause + " order by " + orderBy;
        TypedQuery<Tuple> dataQuery = entityManager.createQuery(dataJpql, Tuple.class);
        params.forEach(dataQuery::setParameter);
        if (pageable.isPaged()) {
            dataQuery.setFirstResult((int) pageable.getOffset());
            dataQuery.setMaxResults(pageable.getPageSize());
        }

        List<CompanyHeaderRow> rows = dataQuery.getResultList().stream()
                .map(t -> new CompanyHeaderRow(t.get(0, Long.class), t.get(1, String.class)))
                .toList();
        return new PageImpl<>(rows, pageable, total);
    }

    public Map<Long, CompanyApplicationAggregateRow> fetchCompanyApplicationMetrics(
            List<Long> companyIds,
            AnalyticsFilter filter
    ) {
        if (companyIds.isEmpty()) {
            return Map.of();
        }
        StringBuilder jpql = new StringBuilder("""
                select
                    c.id,
                    count(a.id),
                    count(case when a.status = :shortlisted then 1 end),
                    count(case when a.status = :selected then 1 end)
                from Application a
                join a.drive d
                join d.company c
                join a.student s
                where c.id in :companyIds
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("companyIds", companyIds);
        params.put("shortlisted", ApplicationStatus.SHORTLISTED);
        params.put("selected", ApplicationStatus.SELECTED);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        if (filter.driveId() != null) {
            jpql.append(" and d.id = :driveId ");
            params.put("driveId", filter.driveId());
        }
        appendDateRangePredicates(jpql, params, filter, "a.appliedAt");
        jpql.append(" group by c.id");

        Map<Long, CompanyApplicationAggregateRow> map = new LinkedHashMap<>();
        for (Tuple t : executeTupleQuery(jpql.toString(), params)) {
            Long id = t.get(0, Long.class);
            map.put(id, new CompanyApplicationAggregateRow(
                    toLong(t.get(1)),
                    toLong(t.get(2)),
                    toLong(t.get(3))
            ));
        }
        return map;
    }

    public Map<Long, CompanyOfferAggregateRow> fetchCompanyOfferMetrics(
            List<Long> companyIds,
            AnalyticsFilter filter
    ) {
        if (companyIds.isEmpty()) {
            return Map.of();
        }
        StringBuilder jpql = new StringBuilder("""
                select
                    c.id,
                    count(case when o.status <> :draft then 1 end),
                    count(case when o.status = :accepted then 1 end)
                from Offer o
                join o.application a
                join a.drive d
                join d.company c
                join a.student s
                where c.id in :companyIds
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("companyIds", companyIds);
        params.put("draft", OfferStatus.DRAFT);
        params.put("accepted", OfferStatus.ACCEPTED);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        if (filter.driveId() != null) {
            jpql.append(" and d.id = :driveId ");
            params.put("driveId", filter.driveId());
        }
        appendFallbackDateRangePredicates(jpql, params, filter, "o.offerReleaseDate", "o.createdAt");
        jpql.append(" group by c.id");

        Map<Long, CompanyOfferAggregateRow> map = new LinkedHashMap<>();
        for (Tuple t : executeTupleQuery(jpql.toString(), params)) {
            Long id = t.get(0, Long.class);
            map.put(id, new CompanyOfferAggregateRow(
                    toLong(t.get(1)),
                    toLong(t.get(2))
            ));
        }
        return map;
    }

    // --- Package Analytics ---

    public List<BigDecimal> fetchFilteredStudentMaxAcceptedPackages(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select max(o.ctcLpa)
                from Offer o
                join o.application a
                join a.student s
                join a.drive d
                where o.status = :accepted
                  and o.ctcLpa is not null
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("accepted", OfferStatus.ACCEPTED);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendFallbackDateRangePredicates(jpql, params, filter, "o.respondedAt", "o.updatedAt");
        jpql.append(" group by s.id order by max(o.ctcLpa) asc");

        TypedQuery<BigDecimal> query = entityManager.createQuery(jpql.toString(), BigDecimal.class);
        params.forEach(query::setParameter);
        return query.getResultList();
    }

    public long countFilteredAcceptedOffers(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select count(o.id)
                from Offer o
                join o.application a
                join a.student s
                join a.drive d
                where o.status = :accepted
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("accepted", OfferStatus.ACCEPTED);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendFallbackDateRangePredicates(jpql, params, filter, "o.respondedAt", "o.updatedAt");

        TypedQuery<Long> query = entityManager.createQuery(jpql.toString(), Long.class);
        params.forEach(query::setParameter);
        Long res = query.getSingleResult();
        return res != null ? res : 0L;
    }

    // --- Recruitment Trend Analytics (Monthly) ---

    public List<MonthlyCountRow> fetchMonthlyApplications(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select year(a.appliedAt), month(a.appliedAt), count(a.id)
                from Application a
                join a.student s
                join a.drive d
                where 1=1
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendDateRangePredicates(jpql, params, filter, "a.appliedAt");
        jpql.append(" group by year(a.appliedAt), month(a.appliedAt) order by year(a.appliedAt) asc, month(a.appliedAt) asc");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> new MonthlyCountRow(
                        t.get(0, Number.class).intValue(),
                        t.get(1, Number.class).intValue(),
                        toLong(t.get(2)),
                        0L
                ))
                .toList();
    }

    public List<MonthlyCountRow> fetchMonthlyCompletedInterviews(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select year(i.scheduledAt), month(i.scheduledAt), count(i.id)
                from Interview i
                join i.application a
                join a.student s
                join a.drive d
                where i.status = :completed
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("completed", InterviewStatus.COMPLETED);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendDateRangePredicates(jpql, params, filter, "i.scheduledAt");
        jpql.append(" group by year(i.scheduledAt), month(i.scheduledAt) order by year(i.scheduledAt) asc, month(i.scheduledAt) asc");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> new MonthlyCountRow(
                        t.get(0, Number.class).intValue(),
                        t.get(1, Number.class).intValue(),
                        toLong(t.get(2)),
                        0L
                ))
                .toList();
    }

    public List<MonthlyCountRow> fetchMonthlyOffersIssued(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select
                    year(coalesce(o.offerReleaseDate, o.createdAt)),
                    month(coalesce(o.offerReleaseDate, o.createdAt)),
                    count(o.id)
                from Offer o
                join o.application a
                join a.student s
                join a.drive d
                where o.status <> :draft
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("draft", OfferStatus.DRAFT);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendFallbackDateRangePredicates(jpql, params, filter, "o.offerReleaseDate", "o.createdAt");
        jpql.append("""
                 group by year(coalesce(o.offerReleaseDate, o.createdAt)), month(coalesce(o.offerReleaseDate, o.createdAt))
                 order by year(coalesce(o.offerReleaseDate, o.createdAt)) asc, month(coalesce(o.offerReleaseDate, o.createdAt)) asc
                """);

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> new MonthlyCountRow(
                        t.get(0, Number.class).intValue(),
                        t.get(1, Number.class).intValue(),
                        toLong(t.get(2)),
                        0L
                ))
                .toList();
    }

    public List<MonthlyCountRow> fetchMonthlyOffersAcceptedAndStudentsPlaced(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select
                    year(coalesce(o.respondedAt, o.updatedAt)),
                    month(coalesce(o.respondedAt, o.updatedAt)),
                    count(o.id),
                    count(distinct s.id)
                from Offer o
                join o.application a
                join a.student s
                join a.drive d
                where o.status = :accepted
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("accepted", OfferStatus.ACCEPTED);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendFallbackDateRangePredicates(jpql, params, filter, "o.respondedAt", "o.updatedAt");
        jpql.append("""
                 group by year(coalesce(o.respondedAt, o.updatedAt)), month(coalesce(o.respondedAt, o.updatedAt))
                 order by year(coalesce(o.respondedAt, o.updatedAt)) asc, month(coalesce(o.respondedAt, o.updatedAt)) asc
                """);

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> new MonthlyCountRow(
                        t.get(0, Number.class).intValue(),
                        t.get(1, Number.class).intValue(),
                        toLong(t.get(2)),
                        toLong(t.get(3))
                ))
                .toList();
    }

    // --- Application Analytics ---

    public ApplicationTotals fetchFilteredApplicationTotals(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select
                    count(a.id),
                    count(case when a.status = :applied then 1 end),
                    count(case when a.status = :underReview then 1 end),
                    count(case when a.status = :shortlisted then 1 end),
                    count(case when a.status = :rejected then 1 end),
                    count(case when a.status = :selected then 1 end),
                    count(case when a.status = :withdrawn then 1 end)
                from Application a
                join a.student s
                join a.drive d
                where 1=1
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("applied", ApplicationStatus.APPLIED);
        params.put("underReview", ApplicationStatus.UNDER_REVIEW);
        params.put("shortlisted", ApplicationStatus.SHORTLISTED);
        params.put("rejected", ApplicationStatus.REJECTED);
        params.put("selected", ApplicationStatus.SELECTED);
        params.put("withdrawn", ApplicationStatus.WITHDRAWN);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendDateRangePredicates(jpql, params, filter, "a.appliedAt");

        Tuple t = executeTupleQuery(jpql.toString(), params).getFirst();
        return new ApplicationTotals(
                toLong(t.get(0)),
                toLong(t.get(1)),
                toLong(t.get(2)),
                toLong(t.get(3)),
                toLong(t.get(4)),
                toLong(t.get(5)),
                toLong(t.get(6))
        );
    }

    public List<BranchBreakdown> fetchApplicationBreakdownByBranch(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select
                    s.branch,
                    count(a.id),
                    count(case when a.status = :shortlisted then 1 end),
                    count(case when a.status = :selected then 1 end),
                    count(case when a.status = :rejected then 1 end),
                    count(case when a.status = :withdrawn then 1 end)
                from Application a
                join a.student s
                join a.drive d
                where 1=1
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("shortlisted", ApplicationStatus.SHORTLISTED);
        params.put("selected", ApplicationStatus.SELECTED);
        params.put("rejected", ApplicationStatus.REJECTED);
        params.put("withdrawn", ApplicationStatus.WITHDRAWN);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendDateRangePredicates(jpql, params, filter, "a.appliedAt");
        jpql.append(" group by s.branch order by s.branch asc");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> BranchBreakdown.builder()
                        .branch(t.get(0, String.class))
                        .totalApplications(toLong(t.get(1)))
                        .shortlisted(toLong(t.get(2)))
                        .selected(toLong(t.get(3)))
                        .rejected(toLong(t.get(4)))
                        .withdrawn(toLong(t.get(5)))
                        .build())
                .toList();
    }

    public List<CompanyBreakdown> fetchApplicationBreakdownByCompany(AnalyticsFilter filter) {
        StringBuilder jpql = new StringBuilder("""
                select
                    c.id,
                    c.companyName,
                    count(a.id),
                    count(case when a.status = :shortlisted then 1 end),
                    count(case when a.status = :selected then 1 end),
                    count(case when a.status = :rejected then 1 end),
                    count(case when a.status = :withdrawn then 1 end)
                from Application a
                join a.student s
                join a.drive d
                join d.company c
                where 1=1
                """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("shortlisted", ApplicationStatus.SHORTLISTED);
        params.put("selected", ApplicationStatus.SELECTED);
        params.put("rejected", ApplicationStatus.REJECTED);
        params.put("withdrawn", ApplicationStatus.WITHDRAWN);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, "d");
        appendDateRangePredicates(jpql, params, filter, "a.appliedAt");
        jpql.append(" group by c.id, c.companyName order by count(a.id) desc, c.companyName asc");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> CompanyBreakdown.builder()
                        .companyId(t.get(0, Long.class))
                        .companyName(t.get(1, String.class))
                        .totalApplications(toLong(t.get(2)))
                        .shortlisted(toLong(t.get(3)))
                        .selected(toLong(t.get(4)))
                        .rejected(toLong(t.get(5)))
                        .withdrawn(toLong(t.get(6)))
                        .build())
                .toList();
    }

    // --- Shared Predicates & Helpers ---

    private void appendStudentCohortPredicates(
            StringBuilder jpql,
            Map<String, Object> params,
            AnalyticsFilter filter,
            String studentAlias,
            boolean includeStudentCreatedDateRange
    ) {
        if (filter.graduationYear() != null) {
            jpql.append(" and ").append(studentAlias).append(".graduationYear = :graduationYear ");
            params.put("graduationYear", filter.graduationYear());
        }
        if (StringUtils.hasText(filter.branch())) {
            jpql.append(" and ").append(studentAlias).append(".branch = :branch ");
            params.put("branch", filter.branch().trim().toUpperCase(Locale.ROOT));
        }
        if (includeStudentCreatedDateRange) {
            appendDateRangePredicates(jpql, params, filter, studentAlias + ".createdAt");
        }
    }

    private void appendDriveCompanyPredicates(
            StringBuilder jpql,
            Map<String, Object> params,
            AnalyticsFilter filter,
            String driveAlias
    ) {
        if (filter.companyId() != null) {
            jpql.append(" and ").append(driveAlias).append(".company.id = :companyId ");
            params.put("companyId", filter.companyId());
        }
        if (filter.driveId() != null) {
            jpql.append(" and ").append(driveAlias).append(".id = :driveId ");
            params.put("driveId", filter.driveId());
        }
    }

    private void appendDateRangePredicates(
            StringBuilder jpql,
            Map<String, Object> params,
            AnalyticsFilter filter,
            String dateExpression
    ) {
        if (filter.dateFrom() != null) {
            jpql.append(" and ").append(dateExpression).append(" >= :dateFrom ");
            params.put("dateFrom", filter.dateFrom());
        }
        if (filter.dateTo() != null) {
            jpql.append(" and ").append(dateExpression).append(" <= :dateTo ");
            params.put("dateTo", filter.dateTo());
        }
    }

    private void appendFallbackDateRangePredicates(
            StringBuilder jpql,
            Map<String, Object> params,
            AnalyticsFilter filter,
            String primaryExpression,
            String fallbackExpression
    ) {
        boolean hasFrom = filter.dateFrom() != null;
        boolean hasTo = filter.dateTo() != null;
        if (!hasFrom && !hasTo) {
            return;
        }
        if (hasFrom) {
            params.put("dateFrom", filter.dateFrom());
        }
        if (hasTo) {
            params.put("dateTo", filter.dateTo());
        }
        jpql.append(" and (");
        appendFallbackDateRangeCondition(jpql, primaryExpression, fallbackExpression, hasFrom, hasTo);
        jpql.append(") ");
    }

    private void appendFallbackDateRangeCondition(
            StringBuilder jpql,
            String primaryExpression,
            String fallbackExpression,
            boolean hasFrom,
            boolean hasTo
    ) {
        jpql.append("(");
        appendRangeBounds(jpql, primaryExpression, hasFrom, hasTo);
        jpql.append(") or (").append(primaryExpression).append(" is null and ");
        appendRangeBounds(jpql, fallbackExpression, hasFrom, hasTo);
        jpql.append(")");
    }

    private void appendRangeBounds(
            StringBuilder jpql,
            String expression,
            boolean hasFrom,
            boolean hasTo
    ) {
        if (hasFrom && hasTo) {
            jpql.append(expression).append(" >= :dateFrom and ").append(expression).append(" <= :dateTo");
        } else if (hasFrom) {
            jpql.append(expression).append(" >= :dateFrom");
        } else {
            jpql.append(expression).append(" <= :dateTo");
        }
    }

    private String resolveCompanyOrderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "c.companyName asc, c.id asc";
        }
        List<String> clauses = new ArrayList<>();
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "asc" : "desc";
            String prop = order.getProperty();
            switch (prop) {
                case "companyName" -> clauses.add("c.companyName " + dir);
                case "id" -> clauses.add("c.id " + dir);
                case "createdAt" -> clauses.add("c.createdAt " + dir);
                default -> throw new BadRequestException("Unsupported company analytics sort field: " + prop);
            }
        }
        return clauses.isEmpty() ? "c.companyName asc, c.id asc" : String.join(", ", clauses);
    }

    private List<Tuple> executeTupleQuery(String jpql, Map<String, Object> params) {
        TypedQuery<Tuple> query = entityManager.createQuery(jpql, Tuple.class);
        params.forEach(query::setParameter);
        return query.getResultList();
    }

    private long toLong(Object val) {
        return val instanceof Number number ? number.longValue() : 0L;
    }

    // --- Typed Projection Records ---

    public record StudentPlacementTotals(
            long totalRegistered,
            long totalEligible,
            long placed,
            long unplaced,
            long optedOut
    ) {
    }

    public record GroupedPlacementRow<K>(
            K groupKey,
            long totalStudents,
            long eligibleStudents,
            long placedStudents,
            long unplacedStudents,
            long optedOutStudents
    ) {
    }

    public record CompanyHeaderRow(Long companyId, String companyName) {
    }

    public record CompanyApplicationAggregateRow(
            long applicationsReceived,
            long shortlistedCandidates,
            long selectedCandidates
    ) {
    }

    public record CompanyOfferAggregateRow(
            long offersIssued,
            long offersAccepted
    ) {
    }

    public record MonthlyCountRow(
            int year,
            int month,
            long primaryCount,
            long secondaryCount
    ) {
    }

    public record ApplicationTotals(
            long totalApplications,
            long applied,
            long underReview,
            long shortlisted,
            long rejected,
            long selected,
            long withdrawn
    ) {
    }
}
