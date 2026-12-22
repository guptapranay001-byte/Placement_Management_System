package com.placement.dashboard.repository;

import com.placement.application.entity.ApplicationStatus;
import com.placement.common.exception.BadRequestException;
import com.placement.common.util.SortValidationUtil;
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
import java.time.LocalDateTime;
import java.time.YearMonth;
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
        Tuple t = executePlacementAggregateQuery(null, null, filter).getFirst();
        return new StudentPlacementTotals(
                toLong(t.get(0)),
                toLong(t.get(1)),
                toLong(t.get(2)),
                toLong(t.get(3)),
                toLong(t.get(4))
        );
    }

    public List<GroupedPlacementRow<String>> fetchPlacementGroupedByBranch(AnalyticsFilter filter) {
        return executePlacementAggregateQuery("s.branch", " group by s.branch order by s.branch asc", filter)
                .stream()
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
        return executePlacementAggregateQuery("s.graduationYear", " group by s.graduationYear order by s.graduationYear asc", filter)
                .stream()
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

    private List<Tuple> executePlacementAggregateQuery(
            String groupFieldExpression,
            String groupAndOrderClause,
            AnalyticsFilter filter
    ) {
        boolean hasCompanyOrDrive = filter.companyId() != null || filter.driveId() != null;
        boolean hasDateFilter = filter.dateFrom() != null || filter.dateTo() != null;
        boolean activityScoped = hasCompanyOrDrive || hasDateFilter;

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("verified", VerificationStatus.VERIFIED);
        params.put("optedOut", PlacementStatus.OPTED_OUT);

        String placedCondition;
        String optedOutCondition;
        String unplacedCondition;

        if (!activityScoped) {
            params.put("placed", PlacementStatus.PLACED);
            params.put("unplaced", PlacementStatus.UNPLACED);
            placedCondition = "s.placementStatus = :placed";
            optedOutCondition = "s.placementStatus = :optedOut";
            unplacedCondition = "s.placementStatus = :unplaced";
        } else {
            params.put("acceptedOffer", OfferStatus.ACCEPTED);
            StringBuilder placedExists = new StringBuilder("""
                    exists (
                        select 1
                        from Offer oPlaced
                        join oPlaced.application aPlaced
                        join aPlaced.drive dPlaced
                        where aPlaced.student.id = s.id
                          and oPlaced.status = :acceptedOffer
                    """);
            appendDriveCompanyPredicates(placedExists, params, filter, "dPlaced");
            appendFallbackDateRangePredicates(placedExists, params, filter, "oPlaced.respondedAt", "oPlaced.updatedAt");
            placedExists.append(")");
            placedCondition = placedExists.toString();
            optedOutCondition = "(not (" + placedCondition + ") and s.placementStatus = :optedOut)";
            unplacedCondition = "(not (" + placedCondition + ") and s.placementStatus <> :optedOut)";
        }

        StringBuilder jpql = new StringBuilder("select ");
        if (groupFieldExpression != null) {
            jpql.append(groupFieldExpression).append(", ");
        }
        jpql.append("count(s.id), ")
                .append("count(case when (s.verificationStatus = :verified and s.placementStatus <> :optedOut) or (")
                .append(placedCondition).append(") then 1 end), ")
                .append("count(case when ").append(placedCondition).append(" then 1 end), ")
                .append("count(case when ").append(unplacedCondition).append(" then 1 end), ")
                .append("count(case when ").append(optedOutCondition).append(" then 1 end) ")
                .append("from Student s where 1=1 ");

        appendStudentCohortPredicates(jpql, params, filter, "s", false);

        if (activityScoped) {
            jpql.append("""
                     and exists (
                        select 1
                        from Application aAct
                        join aAct.drive dAct
                        left join Offer oAct on oAct.application.id = aAct.id
                        where aAct.student.id = s.id
                    """);
            appendDriveCompanyPredicates(jpql, params, filter, "dAct");
            if (hasDateFilter) {
                boolean hasFrom = filter.dateFrom() != null;
                boolean hasTo = filter.dateTo() != null;
                if (hasFrom) {
                    params.put("dateFrom", filter.dateFrom());
                }
                if (hasTo) {
                    params.put("dateTo", filter.dateTo());
                }
                params.put("cancelledInterview", InterviewStatus.CANCELLED);
                params.put("draftOffer", OfferStatus.DRAFT);

                jpql.append(" and ((");
                appendRangeBounds(jpql, "aAct.appliedAt", hasFrom, hasTo);
                jpql.append(") or exists (select 1 from Interview iAct where iAct.application.id = aAct.id and iAct.status <> :cancelledInterview and ");
                appendRangeBounds(jpql, "iAct.scheduledAt", hasFrom, hasTo);
                jpql.append(") or (oAct.id is not null and oAct.status <> :draftOffer and ((");
                appendFallbackDateRangeCondition(jpql, "oAct.offerReleaseDate", "oAct.createdAt", hasFrom, hasTo);
                jpql.append(") or (");
                appendFallbackDateRangeCondition(jpql, "oAct.respondedAt", "oAct.updatedAt", hasFrom, hasTo);
                jpql.append("))))");
            }
            jpql.append(") ");
        }

        if (groupAndOrderClause != null) {
            jpql.append(groupAndOrderClause);
        }

        return executeTupleQuery(jpql.toString(), params);
    }

    // --- Company Analytics ---

    public Page<CompanyHeaderRow> fetchFilteredCompanyPage(AnalyticsFilter filter, Pageable pageable) {
        return fetchFilteredCompanyPage(filter, pageable, false);
    }

    public Page<CompanyHeaderRow> fetchFilteredCompanyPage(
            AnalyticsFilter filter,
            Pageable pageable,
            boolean restrictToBranch
    ) {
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
        if (restrictToBranch && StringUtils.hasText(filter.branch())) {
            String branchCode = filter.branch().trim().toUpperCase(Locale.ROOT);
            params.put("companyBranch", branchCode);
            whereClause.append("""
                     and (
                        exists (
                            select 1 from PlacementDrive pdBranch
                            join pdBranch.eligibleBranches eb
                            where pdBranch.company.id = c.id
                              and upper(eb) = :companyBranch
                        )
                        or exists (
                            select 1 from Application aBranch
                            join aBranch.drive dBranch
                            join aBranch.student sBranch
                            where dBranch.company.id = c.id
                              and sBranch.branch = :companyBranch
                        )
                     )
                    """);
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
            dataQuery.setFirstResult(SortValidationUtil.validateOffset(pageable));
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
        boolean joinStudent = needsStudentJoin(filter);
        StringBuilder jpql = new StringBuilder("""
                select
                    c.id,
                    count(a.id),
                    count(case when a.status = :shortlisted then 1 end),
                    count(case when a.status = :selected then 1 end),
                    count(case when exists (
                        select 1 from Offer oCohort
                        where oCohort.application.id = a.id
                          and oCohort.status = :accepted
                    ) then 1 end)
                from Application a
                join a.drive d
                join d.company c
                """);
        if (joinStudent) {
            jpql.append(" join a.student s ");
        }
        jpql.append(" where c.id in :companyIds ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("companyIds", companyIds);
        params.put("shortlisted", ApplicationStatus.SHORTLISTED);
        params.put("selected", ApplicationStatus.SELECTED);
        params.put("accepted", OfferStatus.ACCEPTED);
        if (joinStudent) {
            appendStudentCohortPredicates(jpql, params, filter, "s", false);
        }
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
                    toLong(t.get(3)),
                    toLong(t.get(4))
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
        boolean joinStudent = needsStudentJoin(filter);
        boolean hasDateFilter = filter.dateFrom() != null || filter.dateTo() != null;
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("companyIds", companyIds);
        params.put("draft", OfferStatus.DRAFT);
        params.put("accepted", OfferStatus.ACCEPTED);

        StringBuilder jpql = new StringBuilder();
        if (!hasDateFilter) {
            jpql.append("""
                    select
                        c.id,
                        count(case when o.status <> :draft then 1 end),
                        count(case when o.status = :accepted then 1 end)
                    from Offer o
                    join o.application a
                    join a.drive d
                    join d.company c
                    """);
            if (joinStudent) {
                jpql.append(" join a.student s ");
            }
            jpql.append(" where c.id in :companyIds ");
            if (joinStudent) {
                appendStudentCohortPredicates(jpql, params, filter, "s", false);
            }
            if (filter.driveId() != null) {
                jpql.append(" and d.id = :driveId ");
                params.put("driveId", filter.driveId());
            }
        } else {
            boolean hasFrom = filter.dateFrom() != null;
            boolean hasTo = filter.dateTo() != null;
            if (hasFrom) {
                params.put("dateFrom", filter.dateFrom());
            }
            if (hasTo) {
                params.put("dateTo", filter.dateTo());
            }

            StringBuilder releaseCond = new StringBuilder();
            appendFallbackDateRangeCondition(releaseCond, "o.offerReleaseDate", "o.createdAt", hasFrom, hasTo);

            StringBuilder respondedCond = new StringBuilder();
            appendFallbackDateRangeCondition(respondedCond, "o.respondedAt", "o.updatedAt", hasFrom, hasTo);

            jpql.append("select c.id, ")
                    .append("count(case when o.status <> :draft and (").append(releaseCond).append(") then 1 end), ")
                    .append("count(case when o.status = :accepted and (").append(respondedCond).append(") then 1 end) ")
                    .append("""
                            from Offer o
                            join o.application a
                            join a.drive d
                            join d.company c
                            """);
            if (joinStudent) {
                jpql.append(" join a.student s ");
            }
            jpql.append(" where c.id in :companyIds ");
            if (joinStudent) {
                appendStudentCohortPredicates(jpql, params, filter, "s", false);
            }
            if (filter.driveId() != null) {
                jpql.append(" and d.id = :driveId ");
                params.put("driveId", filter.driveId());
            }
            jpql.append(" and ((o.status <> :draft and (").append(releaseCond)
                    .append(")) or (o.status = :accepted and (").append(respondedCond).append("))) ");
        }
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

    public List<StudentPackageAggregateRow> fetchFilteredStudentPackageAggregates(AnalyticsFilter filter) {
        boolean joinStudent = needsStudentJoin(filter);
        boolean joinDrive = needsCompanyDriveJoin(filter);
        StringBuilder jpql = new StringBuilder("""
                select max(o.ctcLpa), count(o.id)
                from Offer o
                join o.application a
                """);
        if (joinStudent) {
            jpql.append(" join a.student s ");
        }
        if (joinDrive) {
            jpql.append(" join a.drive d ");
        }
        jpql.append(" where o.status = :accepted ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("accepted", OfferStatus.ACCEPTED);
        if (joinStudent) {
            appendStudentCohortPredicates(jpql, params, filter, "s", false);
        }
        appendDriveCompanyPredicates(jpql, params, filter, joinDrive ? "d" : "a.drive");
        appendFallbackDateRangePredicates(jpql, params, filter, "o.respondedAt", "o.updatedAt");
        jpql.append(" group by a.student.id");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> new StudentPackageAggregateRow(t.get(0, BigDecimal.class), toLong(t.get(1))))
                .toList();
    }

    public List<BigDecimal> fetchFilteredStudentMaxAcceptedPackages(AnalyticsFilter filter) {
        return fetchFilteredStudentPackageAggregates(filter).stream()
                .map(StudentPackageAggregateRow::maxCtcLpa)
                .filter(Objects::nonNull)
                .sorted()
                .toList();
    }

    public long countFilteredAcceptedOffers(AnalyticsFilter filter) {
        return fetchFilteredStudentPackageAggregates(filter).stream()
                .mapToLong(StudentPackageAggregateRow::acceptedOffersCount)
                .sum();
    }

    // --- Recruitment Trend Analytics (Monthly) ---

    public List<MonthlyCountRow> fetchMonthlyApplications(AnalyticsFilter filter) {
        boolean joinStudent = needsStudentJoin(filter);
        boolean joinDrive = needsCompanyDriveJoin(filter);
        StringBuilder jpql = new StringBuilder("""
                select year(a.appliedAt), month(a.appliedAt), count(a.id)
                from Application a
                """);
        if (joinStudent) {
            jpql.append(" join a.student s ");
        }
        if (joinDrive) {
            jpql.append(" join a.drive d ");
        }
        jpql.append(" where a.appliedAt is not null ");
        Map<String, Object> params = new LinkedHashMap<>();
        if (joinStudent) {
            appendStudentCohortPredicates(jpql, params, filter, "s", false);
        }
        appendDriveCompanyPredicates(jpql, params, filter, joinDrive ? "d" : "a.drive");
        appendDateRangePredicates(jpql, params, filter, "a.appliedAt");
        jpql.append(" group by year(a.appliedAt), month(a.appliedAt) order by year(a.appliedAt) asc, month(a.appliedAt) asc");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> toMonthlyCountRow(t.get(0, Number.class), t.get(1, Number.class), toLong(t.get(2)), 0L))
                .filter(Objects::nonNull)
                .toList();
    }

    public List<MonthlyCountRow> fetchMonthlyCompletedInterviews(AnalyticsFilter filter) {
        boolean joinStudent = needsStudentJoin(filter);
        boolean joinDrive = needsCompanyDriveJoin(filter);
        boolean joinApp = joinStudent || joinDrive || filter.driveId() != null;
        StringBuilder jpql = new StringBuilder("""
                select year(i.scheduledAt), month(i.scheduledAt), count(i.id)
                from Interview i
                """);
        if (joinApp) {
            jpql.append(" join i.application a ");
            if (joinStudent) {
                jpql.append(" join a.student s ");
            }
            if (joinDrive) {
                jpql.append(" join a.drive d ");
            }
        }
        jpql.append(" where i.status = :completed and i.scheduledAt is not null ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("completed", InterviewStatus.COMPLETED);
        if (joinApp) {
            if (joinStudent) {
                appendStudentCohortPredicates(jpql, params, filter, "s", false);
            }
            appendDriveCompanyPredicates(jpql, params, filter, joinDrive ? "d" : "a.drive");
        }
        appendDateRangePredicates(jpql, params, filter, "i.scheduledAt");
        jpql.append(" group by year(i.scheduledAt), month(i.scheduledAt) order by year(i.scheduledAt) asc, month(i.scheduledAt) asc");

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> toMonthlyCountRow(t.get(0, Number.class), t.get(1, Number.class), toLong(t.get(2)), 0L))
                .filter(Objects::nonNull)
                .toList();
    }

    public List<MonthlyCountRow> fetchMonthlyOffersIssued(AnalyticsFilter filter) {
        boolean joinStudent = needsStudentJoin(filter);
        boolean joinDrive = needsCompanyDriveJoin(filter);
        boolean joinApp = joinStudent || joinDrive || filter.driveId() != null;
        StringBuilder jpql = new StringBuilder("""
                select
                    year(coalesce(o.offerReleaseDate, o.createdAt)),
                    month(coalesce(o.offerReleaseDate, o.createdAt)),
                    count(o.id)
                from Offer o
                """);
        if (joinApp) {
            jpql.append(" join o.application a ");
            if (joinStudent) {
                jpql.append(" join a.student s ");
            }
            if (joinDrive) {
                jpql.append(" join a.drive d ");
            }
        }
        jpql.append(" where o.status <> :draft and coalesce(o.offerReleaseDate, o.createdAt) is not null ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("draft", OfferStatus.DRAFT);
        if (joinApp) {
            if (joinStudent) {
                appendStudentCohortPredicates(jpql, params, filter, "s", false);
            }
            appendDriveCompanyPredicates(jpql, params, filter, joinDrive ? "d" : "a.drive");
        }
        appendFallbackDateRangePredicates(jpql, params, filter, "o.offerReleaseDate", "o.createdAt");
        jpql.append("""
                 group by year(coalesce(o.offerReleaseDate, o.createdAt)), month(coalesce(o.offerReleaseDate, o.createdAt))
                 order by year(coalesce(o.offerReleaseDate, o.createdAt)) asc, month(coalesce(o.offerReleaseDate, o.createdAt)) asc
                """);

        return executeTupleQuery(jpql.toString(), params).stream()
                .map(t -> toMonthlyCountRow(t.get(0, Number.class), t.get(1, Number.class), toLong(t.get(2)), 0L))
                .filter(Objects::nonNull)
                .toList();
    }

    public List<MonthlyCountRow> fetchMonthlyOffersAcceptedAndStudentsPlaced(AnalyticsFilter filter) {
        boolean joinStudent = needsStudentJoin(filter);
        boolean joinDrive = needsCompanyDriveJoin(filter);
        boolean joinApp = joinStudent || joinDrive || filter.driveId() != null;

        StringBuilder offersJpql = new StringBuilder("""
                select
                    year(coalesce(o.respondedAt, o.updatedAt)),
                    month(coalesce(o.respondedAt, o.updatedAt)),
                    count(o.id)
                from Offer o
                """);
        if (joinApp) {
            offersJpql.append(" join o.application a ");
            if (joinStudent) {
                offersJpql.append(" join a.student s ");
            }
            if (joinDrive) {
                offersJpql.append(" join a.drive d ");
            }
        }
        offersJpql.append(" where o.status = :accepted and coalesce(o.respondedAt, o.updatedAt) is not null ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("accepted", OfferStatus.ACCEPTED);
        if (joinApp) {
            if (joinStudent) {
                appendStudentCohortPredicates(offersJpql, params, filter, "s", false);
            }
            appendDriveCompanyPredicates(offersJpql, params, filter, joinDrive ? "d" : "a.drive");
        }
        appendFallbackDateRangePredicates(offersJpql, params, filter, "o.respondedAt", "o.updatedAt");
        offersJpql.append("""
                 group by year(coalesce(o.respondedAt, o.updatedAt)), month(coalesce(o.respondedAt, o.updatedAt))
                 order by year(coalesce(o.respondedAt, o.updatedAt)) asc, month(coalesce(o.respondedAt, o.updatedAt)) asc
                """);

        Map<YearMonth, Long> offersAcceptedByMonth = new TreeMap<>();
        for (Tuple t : executeTupleQuery(offersJpql.toString(), params)) {
            MonthlyCountRow row = toMonthlyCountRow(t.get(0, Number.class), t.get(1, Number.class), toLong(t.get(2)), 0L);
            if (row != null) {
                offersAcceptedByMonth.put(YearMonth.of(row.year(), row.month()), row.primaryCount());
            }
        }

        // Count each student once in the month of their earliest accepted offer within the filtered scope.
        StringBuilder firstPlacedJpql = new StringBuilder("""
                select min(coalesce(o.respondedAt, o.updatedAt))
                from Offer o
                join o.application a
                """);
        if (joinStudent) {
            firstPlacedJpql.append(" join a.student s ");
        }
        if (joinDrive) {
            firstPlacedJpql.append(" join a.drive d ");
        }
        firstPlacedJpql.append(" where o.status = :accepted and coalesce(o.respondedAt, o.updatedAt) is not null ");
        Map<String, Object> studentParams = new LinkedHashMap<>();
        studentParams.put("accepted", OfferStatus.ACCEPTED);
        if (joinStudent) {
            appendStudentCohortPredicates(firstPlacedJpql, studentParams, filter, "s", false);
        }
        appendDriveCompanyPredicates(firstPlacedJpql, studentParams, filter, joinDrive ? "d" : "a.drive");
        appendFallbackDateRangePredicates(firstPlacedJpql, studentParams, filter, "o.respondedAt", "o.updatedAt");
        firstPlacedJpql.append(" group by a.student.id");

        TypedQuery<LocalDateTime> studentQuery = entityManager.createQuery(firstPlacedJpql.toString(), LocalDateTime.class);
        studentParams.forEach(studentQuery::setParameter);

        Map<YearMonth, Long> studentsPlacedByMonth = new TreeMap<>();
        for (LocalDateTime firstAcceptedAt : studentQuery.getResultList()) {
            if (firstAcceptedAt != null) {
                YearMonth ym = YearMonth.from(firstAcceptedAt);
                studentsPlacedByMonth.merge(ym, 1L, Long::sum);
            }
        }

        Set<YearMonth> allMonths = new TreeSet<>(offersAcceptedByMonth.keySet());
        allMonths.addAll(studentsPlacedByMonth.keySet());

        return allMonths.stream()
                .map(ym -> new MonthlyCountRow(
                        ym.getYear(),
                        ym.getMonthValue(),
                        offersAcceptedByMonth.getOrDefault(ym, 0L),
                        studentsPlacedByMonth.getOrDefault(ym, 0L)
                ))
                .toList();
    }

    // --- Application Analytics ---

    public ApplicationTotals fetchFilteredApplicationTotals(AnalyticsFilter filter) {
        boolean joinStudent = needsStudentJoin(filter);
        boolean joinDrive = needsCompanyDriveJoin(filter);
        StringBuilder jpql = new StringBuilder("""
                select
                    count(a.id),
                    count(case when a.status = :applied then 1 end),
                    count(case when a.status = :underReview then 1 end),
                    count(case when a.status = :shortlisted then 1 end),
                    count(case when a.status = :rejected then 1 end),
                    count(case when a.status = :selected then 1 end),
                    count(case when a.status = :withdrawn then 1 end),
                    count(case when a.status = :cancelled then 1 end)
                from Application a
                """);
        if (joinStudent) {
            jpql.append(" join a.student s ");
        }
        if (joinDrive) {
            jpql.append(" join a.drive d ");
        }
        jpql.append(" where 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("applied", ApplicationStatus.APPLIED);
        params.put("underReview", ApplicationStatus.UNDER_REVIEW);
        params.put("shortlisted", ApplicationStatus.SHORTLISTED);
        params.put("rejected", ApplicationStatus.REJECTED);
        params.put("selected", ApplicationStatus.SELECTED);
        params.put("withdrawn", ApplicationStatus.WITHDRAWN);
        params.put("cancelled", ApplicationStatus.CANCELLED);
        if (joinStudent) {
            appendStudentCohortPredicates(jpql, params, filter, "s", false);
        }
        appendDriveCompanyPredicates(jpql, params, filter, joinDrive ? "d" : "a.drive");
        appendDateRangePredicates(jpql, params, filter, "a.appliedAt");

        Tuple t = executeTupleQuery(jpql.toString(), params).getFirst();
        return new ApplicationTotals(
                toLong(t.get(0)),
                toLong(t.get(1)),
                toLong(t.get(2)),
                toLong(t.get(3)),
                toLong(t.get(4)),
                toLong(t.get(5)),
                toLong(t.get(6)),
                toLong(t.get(7))
        );
    }

    public List<BranchBreakdown> fetchApplicationBreakdownByBranch(AnalyticsFilter filter) {
        boolean joinDrive = needsCompanyDriveJoin(filter);
        StringBuilder jpql = new StringBuilder("""
                select
                    s.branch,
                    count(a.id),
                    count(case when a.status = :shortlisted then 1 end),
                    count(case when a.status = :selected then 1 end),
                    count(case when a.status = :rejected then 1 end),
                    count(case when a.status = :withdrawn then 1 end),
                    count(case when a.status = :cancelled then 1 end)
                from Application a
                join a.student s
                """);
        if (joinDrive) {
            jpql.append(" join a.drive d ");
        }
        jpql.append(" where 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("shortlisted", ApplicationStatus.SHORTLISTED);
        params.put("selected", ApplicationStatus.SELECTED);
        params.put("rejected", ApplicationStatus.REJECTED);
        params.put("withdrawn", ApplicationStatus.WITHDRAWN);
        params.put("cancelled", ApplicationStatus.CANCELLED);
        appendStudentCohortPredicates(jpql, params, filter, "s", false);
        appendDriveCompanyPredicates(jpql, params, filter, joinDrive ? "d" : "a.drive");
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
                        .cancelled(toLong(t.get(6)))
                        .build())
                .toList();
    }

    public List<CompanyBreakdown> fetchApplicationBreakdownByCompany(AnalyticsFilter filter) {
        boolean joinStudent = needsStudentJoin(filter);
        StringBuilder jpql = new StringBuilder("""
                select
                    c.id,
                    c.companyName,
                    count(a.id),
                    count(case when a.status = :shortlisted then 1 end),
                    count(case when a.status = :selected then 1 end),
                    count(case when a.status = :rejected then 1 end),
                    count(case when a.status = :withdrawn then 1 end),
                    count(case when a.status = :cancelled then 1 end)
                from Application a
                join a.drive d
                join d.company c
                """);
        if (joinStudent) {
            jpql.append(" join a.student s ");
        }
        jpql.append(" where 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("shortlisted", ApplicationStatus.SHORTLISTED);
        params.put("selected", ApplicationStatus.SELECTED);
        params.put("rejected", ApplicationStatus.REJECTED);
        params.put("withdrawn", ApplicationStatus.WITHDRAWN);
        params.put("cancelled", ApplicationStatus.CANCELLED);
        if (joinStudent) {
            appendStudentCohortPredicates(jpql, params, filter, "s", false);
        }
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
                        .cancelled(toLong(t.get(7)))
                        .build())
                .toList();
    }

    // --- Shared Predicates & Helpers ---

    private boolean needsStudentJoin(AnalyticsFilter filter) {
        return filter.graduationYear() != null || StringUtils.hasText(filter.branch());
    }

    private boolean needsCompanyDriveJoin(AnalyticsFilter filter) {
        return filter.companyId() != null;
    }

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
        boolean hasIdClause = false;
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "asc" : "desc";
            String prop = order.getProperty();
            switch (prop) {
                case "companyName" -> clauses.add("c.companyName " + dir);
                case "id" -> {
                    clauses.add("c.id " + dir);
                    hasIdClause = true;
                }
                case "createdAt" -> clauses.add("c.createdAt " + dir);
                default -> throw new BadRequestException("Unsupported company analytics sort field: " + prop);
            }
        }
        if (clauses.isEmpty()) {
            return "c.companyName asc, c.id asc";
        }
        if (!hasIdClause) {
            clauses.add("c.id asc");
        }
        return String.join(", ", clauses);
    }

    private MonthlyCountRow toMonthlyCountRow(
            Number yearNum,
            Number monthNum,
            long primaryCount,
            long secondaryCount
    ) {
        if (yearNum == null || monthNum == null) {
            return null;
        }
        int year = yearNum.intValue();
        int month = monthNum.intValue();
        if (month < 1 || month > 12) {
            return null;
        }
        return new MonthlyCountRow(year, month, primaryCount, secondaryCount);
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
            long selectedCandidates,
            long cohortAcceptedOffers
    ) {
        public CompanyApplicationAggregateRow(
                long applicationsReceived,
                long shortlistedCandidates,
                long selectedCandidates
        ) {
            this(applicationsReceived, shortlistedCandidates, selectedCandidates, -1L);
        }
    }

    public record CompanyOfferAggregateRow(
            long offersIssued,
            long offersAccepted
    ) {
    }

    public record StudentPackageAggregateRow(
            BigDecimal maxCtcLpa,
            long acceptedOffersCount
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
            long withdrawn,
            long cancelled
    ) {
    }
}
