package com.placement.dashboard.repository;

import com.placement.application.entity.ApplicationStatus;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.dashboard.dto.AdminDashboardResponse.*;
import com.placement.dashboard.dto.BranchAdminDashboardResponse.BranchDriveStatistics;
import com.placement.dashboard.dto.CompanyDashboardResponse.*;
import com.placement.dashboard.dto.StudentDashboardResponse.*;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.notification.entity.NotificationType;
import com.placement.offer.entity.OfferStatus;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.service.DriveEligibilityCalculator;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Optimized aggregate JPQL and DTO-scalar repository for Admin, Student, and Company dashboards.
 */
@Repository
public class DashboardQueryRepository {

    @PersistenceContext
    private EntityManager entityManager;

    // --- Admin Aggregates ---

    public StudentStatistics fetchAdminStudentStatistics() {
        return fetchAdminStudentStatisticsWithEligible().studentStatistics();
    }

    public BranchStudentAggregate fetchAdminStudentStatisticsWithEligible() {
        Tuple t = entityManager.createQuery("""
                        select
                            count(s.id),
                            count(case when s.verificationStatus = :verified then 1 end),
                            count(case when s.verificationStatus = :pendingVerify then 1 end),
                            count(case when s.verificationStatus = :rejectedVerify then 1 end),
                            count(case when s.placementStatus = :placed then 1 end),
                            count(case when s.placementStatus = :unplaced then 1 end),
                            count(case when s.placementStatus = :optedOut then 1 end),
                            count(case when (s.verificationStatus = :verified and s.placementStatus <> :optedOut)
                                         or s.placementStatus = :placed then 1 end)
                        from Student s
                        """, Tuple.class)
                .setParameter("verified", VerificationStatus.VERIFIED)
                .setParameter("pendingVerify", VerificationStatus.PENDING)
                .setParameter("rejectedVerify", VerificationStatus.REJECTED)
                .setParameter("placed", PlacementStatus.PLACED)
                .setParameter("unplaced", PlacementStatus.UNPLACED)
                .setParameter("optedOut", PlacementStatus.OPTED_OUT)
                .getSingleResult();

        StudentStatistics stats = StudentStatistics.builder()
                .totalRegisteredStudents(toLong(t.get(0)))
                .verifiedStudents(toLong(t.get(1)))
                .pendingVerificationStudents(toLong(t.get(2)))
                .rejectedStudents(toLong(t.get(3)))
                .placedStudents(toLong(t.get(4)))
                .unplacedStudents(toLong(t.get(5)))
                .optedOutStudents(toLong(t.get(6)))
                .build();
        return new BranchStudentAggregate(stats, toLong(t.get(7)));
    }

    public BranchStudentAggregate fetchBranchStudentStatisticsWithEligible(String branchCode) {
        if (branchCode == null || branchCode.isBlank()) {
            return new BranchStudentAggregate(StudentStatistics.builder().build(), 0L);
        }
        String normalizedBranch = branchCode.trim().toUpperCase(Locale.ROOT);
        Tuple t = entityManager.createQuery("""
                        select
                            count(s.id),
                            count(case when s.verificationStatus = :verified then 1 end),
                            count(case when s.verificationStatus = :pendingVerify then 1 end),
                            count(case when s.verificationStatus = :rejectedVerify then 1 end),
                            count(case when s.placementStatus = :placed then 1 end),
                            count(case when s.placementStatus = :unplaced then 1 end),
                            count(case when s.placementStatus = :optedOut then 1 end),
                            count(case when (s.verificationStatus = :verified and s.placementStatus <> :optedOut)
                                         or s.placementStatus = :placed then 1 end)
                        from Student s
                        where s.branch = :branchCode
                        """, Tuple.class)
                .setParameter("branchCode", normalizedBranch)
                .setParameter("verified", VerificationStatus.VERIFIED)
                .setParameter("pendingVerify", VerificationStatus.PENDING)
                .setParameter("rejectedVerify", VerificationStatus.REJECTED)
                .setParameter("placed", PlacementStatus.PLACED)
                .setParameter("unplaced", PlacementStatus.UNPLACED)
                .setParameter("optedOut", PlacementStatus.OPTED_OUT)
                .getSingleResult();

        StudentStatistics stats = StudentStatistics.builder()
                .totalRegisteredStudents(toLong(t.get(0)))
                .verifiedStudents(toLong(t.get(1)))
                .pendingVerificationStudents(toLong(t.get(2)))
                .rejectedStudents(toLong(t.get(3)))
                .placedStudents(toLong(t.get(4)))
                .unplacedStudents(toLong(t.get(5)))
                .optedOutStudents(toLong(t.get(6)))
                .build();
        return new BranchStudentAggregate(stats, toLong(t.get(7)));
    }

    public BranchDriveStatistics fetchBranchDriveStatistics(String branchCode, LocalDateTime now) {
        if (branchCode == null || branchCode.isBlank()) {
            return BranchDriveStatistics.builder().build();
        }
        String normalizedBranch = branchCode.trim().toUpperCase(Locale.ROOT);
        Tuple t = entityManager.createQuery("""
                        select
                            count(distinct d.id),
                            count(distinct case when d.status = :open then d.id end),
                            count(distinct case when d.status = :open
                                                 and c.verificationStatus = :verified
                                                 and cu.enabled = true
                                                 and d.applicationOpeningDate <= :now
                                                 and d.applicationClosingDate >= :now then d.id end),
                            count(distinct case when d.status = :draft then d.id end),
                            count(distinct case when d.status = :closed then d.id end),
                            count(distinct case when d.status = :completed then d.id end),
                            count(distinct case when d.status = :cancelled then d.id end)
                        from PlacementDrive d
                        join d.company c
                        join c.user cu
                        join d.eligibleBranches b
                        where b = :branchCode
                        """, Tuple.class)
                .setParameter("branchCode", normalizedBranch)
                .setParameter("open", DriveStatus.OPEN)
                .setParameter("verified", CompanyVerificationStatus.VERIFIED)
                .setParameter("draft", DriveStatus.DRAFT)
                .setParameter("closed", DriveStatus.CLOSED)
                .setParameter("completed", DriveStatus.COMPLETED)
                .setParameter("cancelled", DriveStatus.CANCELLED)
                .setParameter("now", now)
                .getSingleResult();

        return BranchDriveStatistics.builder()
                .totalAccessibleDrives(toLong(t.get(0)))
                .openDrives(toLong(t.get(1)))
                .currentlyOpenDrives(toLong(t.get(2)))
                .draftDrives(toLong(t.get(3)))
                .closedDrives(toLong(t.get(4)))
                .completedDrives(toLong(t.get(5)))
                .cancelledDrives(toLong(t.get(6)))
                .build();
    }

    public List<BigDecimal> fetchDistinctPlacedStudentPackagesAscendingForBranch(String branchCode) {
        if (branchCode == null || branchCode.isBlank()) {
            return List.of();
        }
        return entityManager.createQuery("""
                        select max(o.ctcLpa)
                        from Offer o
                        where o.status = :accepted
                          and o.ctcLpa is not null
                          and o.application.student.branch = :branchCode
                        group by o.application.student.id
                        order by max(o.ctcLpa) asc
                        """, BigDecimal.class)
                .setParameter("accepted", OfferStatus.ACCEPTED)
                .setParameter("branchCode", branchCode.trim().toUpperCase(Locale.ROOT))
                .getResultList();
    }

    public long countAcceptedOffersForBranch(String branchCode) {
        if (branchCode == null || branchCode.isBlank()) {
            return 0L;
        }
        Long count = entityManager.createQuery("""
                        select count(o.id)
                        from Offer o
                        where o.status = :accepted
                          and o.application.student.branch = :branchCode
                        """, Long.class)
                .setParameter("accepted", OfferStatus.ACCEPTED)
                .setParameter("branchCode", branchCode.trim().toUpperCase(Locale.ROOT))
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public CompanyStatistics fetchAdminCompanyStatistics() {
        Tuple t = entityManager.createQuery("""
                        select
                            count(c.id),
                            count(case when c.verificationStatus = :verified then 1 end),
                            count(case when c.verificationStatus = :pending then 1 end),
                            count(case when c.verificationStatus = :rejected then 1 end)
                        from Company c
                        """, Tuple.class)
                .setParameter("verified", CompanyVerificationStatus.VERIFIED)
                .setParameter("pending", CompanyVerificationStatus.PENDING)
                .setParameter("rejected", CompanyVerificationStatus.REJECTED)
                .getSingleResult();

        return CompanyStatistics.builder()
                .totalCompanies(toLong(t.get(0)))
                .verifiedCompanies(toLong(t.get(1)))
                .pendingVerificationCompanies(toLong(t.get(2)))
                .rejectedCompanies(toLong(t.get(3)))
                .build();
    }

    public PlacementDriveStatistics fetchAdminDriveStatistics() {
        Tuple t = entityManager.createQuery("""
                        select
                            count(d.id),
                            count(case when d.status = :open then 1 end),
                            count(case when d.status = :draft then 1 end),
                            count(case when d.status = :closed then 1 end),
                            count(case when d.status = :completed then 1 end),
                            count(case when d.status = :cancelled then 1 end)
                        from PlacementDrive d
                        """, Tuple.class)
                .setParameter("open", DriveStatus.OPEN)
                .setParameter("draft", DriveStatus.DRAFT)
                .setParameter("closed", DriveStatus.CLOSED)
                .setParameter("completed", DriveStatus.COMPLETED)
                .setParameter("cancelled", DriveStatus.CANCELLED)
                .getSingleResult();

        return PlacementDriveStatistics.builder()
                .totalDrives(toLong(t.get(0)))
                .openDrives(toLong(t.get(1)))
                .draftDrives(toLong(t.get(2)))
                .closedDrives(toLong(t.get(3)))
                .completedDrives(toLong(t.get(4)))
                .cancelledDrives(toLong(t.get(5)))
                .build();
    }

    public ApplicationStatistics fetchAdminApplicationStatistics() {
        Tuple t = entityManager.createQuery("""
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
                        """, Tuple.class)
                .setParameter("applied", ApplicationStatus.APPLIED)
                .setParameter("underReview", ApplicationStatus.UNDER_REVIEW)
                .setParameter("shortlisted", ApplicationStatus.SHORTLISTED)
                .setParameter("rejected", ApplicationStatus.REJECTED)
                .setParameter("selected", ApplicationStatus.SELECTED)
                .setParameter("withdrawn", ApplicationStatus.WITHDRAWN)
                .setParameter("cancelled", ApplicationStatus.CANCELLED)
                .getSingleResult();

        return ApplicationStatistics.builder()
                .totalApplications(toLong(t.get(0)))
                .applied(toLong(t.get(1)))
                .underReview(toLong(t.get(2)))
                .shortlisted(toLong(t.get(3)))
                .rejected(toLong(t.get(4)))
                .selected(toLong(t.get(5)))
                .withdrawn(toLong(t.get(6)))
                .cancelled(toLong(t.get(7)))
                .build();
    }

    public InterviewStatistics fetchAdminInterviewStatistics() {
        Tuple t = entityManager.createQuery("""
                        select
                            count(i.id),
                            count(case when i.status = :scheduled then 1 end),
                            count(case when i.status = :rescheduled then 1 end),
                            count(case when i.status = :completed then 1 end),
                            count(case when i.status = :cancelled then 1 end),
                            count(case when i.status = :noShow then 1 end)
                        from Interview i
                        """, Tuple.class)
                .setParameter("scheduled", InterviewStatus.SCHEDULED)
                .setParameter("rescheduled", InterviewStatus.RESCHEDULED)
                .setParameter("completed", InterviewStatus.COMPLETED)
                .setParameter("cancelled", InterviewStatus.CANCELLED)
                .setParameter("noShow", InterviewStatus.NO_SHOW)
                .getSingleResult();

        return InterviewStatistics.builder()
                .totalInterviews(toLong(t.get(0)))
                .scheduled(toLong(t.get(1)))
                .rescheduled(toLong(t.get(2)))
                .completed(toLong(t.get(3)))
                .cancelled(toLong(t.get(4)))
                .noShow(toLong(t.get(5)))
                .build();
    }

    public OfferStatistics fetchAdminOfferStatistics(LocalDateTime now) {
        Tuple t = entityManager.createQuery("""
                        select
                            count(o.id),
                            count(case when o.status = :draft then 1 end),
                            count(case when o.status = :pending and o.offerExpiryDate > :now then 1 end),
                            count(case when o.status = :accepted then 1 end),
                            count(case when o.status = :rejected then 1 end),
                            count(case when o.status = :expired
                                          or (o.status = :pending and o.offerExpiryDate <= :now) then 1 end),
                            count(case when o.status = :withdrawn then 1 end)
                        from Offer o
                        """, Tuple.class)
                .setParameter("draft", OfferStatus.DRAFT)
                .setParameter("pending", OfferStatus.PENDING)
                .setParameter("accepted", OfferStatus.ACCEPTED)
                .setParameter("rejected", OfferStatus.REJECTED)
                .setParameter("expired", OfferStatus.EXPIRED)
                .setParameter("withdrawn", OfferStatus.WITHDRAWN)
                .setParameter("now", now)
                .getSingleResult();

        return OfferStatistics.builder()
                .totalOffers(toLong(t.get(0)))
                .draft(toLong(t.get(1)))
                .pending(toLong(t.get(2)))
                .accepted(toLong(t.get(3)))
                .rejected(toLong(t.get(4)))
                .expired(toLong(t.get(5)))
                .withdrawn(toLong(t.get(6)))
                .build();
    }

    /**
     * Computes one representative package (highest accepted CTC) per distinct placed student,
     * eliminating duplicate offer inflation and ignoring null CTC records.
     */
    public List<BigDecimal> fetchDistinctPlacedStudentPackagesAscending() {
        return entityManager.createQuery("""
                        select max(o.ctcLpa)
                        from Offer o
                        where o.status = :accepted
                          and o.ctcLpa is not null
                        group by o.application.student.id
                        order by max(o.ctcLpa) asc
                        """, BigDecimal.class)
                .setParameter("accepted", OfferStatus.ACCEPTED)
                .getResultList();
    }

    // --- Student Aggregates & Previews ---

    public ApplicationOverview fetchStudentApplicationStats(Long studentId) {
        Tuple t = entityManager.createQuery("""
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
                        where a.student.id = :studentId
                        """, Tuple.class)
                .setParameter("studentId", studentId)
                .setParameter("applied", ApplicationStatus.APPLIED)
                .setParameter("underReview", ApplicationStatus.UNDER_REVIEW)
                .setParameter("shortlisted", ApplicationStatus.SHORTLISTED)
                .setParameter("rejected", ApplicationStatus.REJECTED)
                .setParameter("selected", ApplicationStatus.SELECTED)
                .setParameter("withdrawn", ApplicationStatus.WITHDRAWN)
                .setParameter("cancelled", ApplicationStatus.CANCELLED)
                .getSingleResult();

        return ApplicationOverview.builder()
                .totalApplications(toLong(t.get(0)))
                .applied(toLong(t.get(1)))
                .underReview(toLong(t.get(2)))
                .shortlisted(toLong(t.get(3)))
                .rejected(toLong(t.get(4)))
                .selected(toLong(t.get(5)))
                .withdrawn(toLong(t.get(6)))
                .cancelled(toLong(t.get(7)))
                .build();
    }

    public InterviewOverview fetchStudentInterviewStats(Long studentId, LocalDateTime now) {
        Tuple t = entityManager.createQuery("""
                        select
                            count(i.id),
                            count(case when i.status in (:scheduled, :rescheduled) and i.scheduledAt > :now then 1 end),
                            count(case when i.status in (:scheduled, :rescheduled) and i.scheduledAt <= :now then 1 end),
                            count(case when i.status = :completed then 1 end),
                            count(case when i.status = :cancelled then 1 end),
                            count(case when i.status = :noShow then 1 end)
                        from Interview i
                        where i.application.student.id = :studentId
                        """, Tuple.class)
                .setParameter("studentId", studentId)
                .setParameter("scheduled", InterviewStatus.SCHEDULED)
                .setParameter("rescheduled", InterviewStatus.RESCHEDULED)
                .setParameter("completed", InterviewStatus.COMPLETED)
                .setParameter("cancelled", InterviewStatus.CANCELLED)
                .setParameter("noShow", InterviewStatus.NO_SHOW)
                .setParameter("now", now)
                .getSingleResult();

        return InterviewOverview.builder()
                .totalInterviews(toLong(t.get(0)))
                .upcomingInterviews(toLong(t.get(1)))
                .overdueInterviews(toLong(t.get(2)))
                .completedInterviews(toLong(t.get(3)))
                .cancelledInterviews(toLong(t.get(4)))
                .noShowInterviews(toLong(t.get(5)))
                .build();
    }

    public OfferOverview fetchStudentOfferStats(Long studentId, LocalDateTime now) {
        Tuple t = entityManager.createQuery("""
                        select
                            count(o.id),
                            count(case when o.status = :pending and o.offerExpiryDate > :now then 1 end),
                            count(case when o.status = :accepted then 1 end),
                            count(case when o.status = :rejected then 1 end),
                            count(case when o.status = :expired
                                          or (o.status = :pending and o.offerExpiryDate <= :now) then 1 end),
                            count(case when o.status = :withdrawn then 1 end)
                        from Offer o
                        where o.application.student.id = :studentId
                          and o.status <> :draft
                        """, Tuple.class)
                .setParameter("studentId", studentId)
                .setParameter("draft", OfferStatus.DRAFT)
                .setParameter("pending", OfferStatus.PENDING)
                .setParameter("accepted", OfferStatus.ACCEPTED)
                .setParameter("rejected", OfferStatus.REJECTED)
                .setParameter("expired", OfferStatus.EXPIRED)
                .setParameter("withdrawn", OfferStatus.WITHDRAWN)
                .setParameter("now", now)
                .getSingleResult();

        return OfferOverview.builder()
                .totalReceivedOffers(toLong(t.get(0)))
                .pendingOffers(toLong(t.get(1)))
                .acceptedOffers(toLong(t.get(2)))
                .rejectedOffers(toLong(t.get(3)))
                .expiredOffers(toLong(t.get(4)))
                .withdrawnOffers(toLong(t.get(5)))
                .build();
    }

    public long countCurrentlyOpenDrives(LocalDateTime now) {
        Long count = entityManager.createQuery("""
                        select count(d.id)
                        from PlacementDrive d
                        where d.status = :open
                          and d.company.verificationStatus = :verified
                          and d.company.user.enabled = true
                          and d.applicationOpeningDate <= :now
                          and d.applicationClosingDate >= :now
                        """, Long.class)
                .setParameter("open", DriveStatus.OPEN)
                .setParameter("verified", CompanyVerificationStatus.VERIFIED)
                .setParameter("now", now)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public long countCurrentlyOpenDrivesForBranch(String authoritativeBranch, LocalDateTime now) {
        if (authoritativeBranch == null || authoritativeBranch.isBlank()) {
            return 0L;
        }
        Long count = entityManager.createQuery("""
                        select count(distinct d.id)
                        from PlacementDrive d
                        join d.company c
                        join c.user cu
                        join d.eligibleBranches b
                        where d.status = :open
                          and c.verificationStatus = :verified
                          and cu.enabled = true
                          and d.applicationOpeningDate <= :now
                          and d.applicationClosingDate >= :now
                          and b = :branchCode
                        """, Long.class)
                .setParameter("open", DriveStatus.OPEN)
                .setParameter("verified", CompanyVerificationStatus.VERIFIED)
                .setParameter("now", now)
                .setParameter("branchCode", authoritativeBranch.trim().toUpperCase(Locale.ROOT))
                .getSingleResult();
        return count != null ? count : 0L;
    }

    public List<PlacementDrive> findCandidateOpenDrivesForEligibility(Student student, LocalDateTime now) {
        DepartmentBranch branch = DriveEligibilityCalculator.resolveAuthoritativeStudentBranch(student);
        if (branch == null) {
            return List.of();
        }
        return findCandidateOpenDrivesForEligibility(student, branch.getCode(), now);
    }

    public List<PlacementDrive> findCandidateOpenDrivesForEligibility(
            Student student,
            String authoritativeBranch,
            LocalDateTime now
    ) {
        if (authoritativeBranch == null
                || authoritativeBranch.isBlank()
                || student.getGraduationYear() == null
                || student.getCgpa() == null
                || student.getActiveBacklogs() == null) {
            return List.of();
        }
        return entityManager.createQuery("""
                        select distinct d
                        from PlacementDrive d
                        join fetch d.company c
                        join fetch c.user cu
                        join d.eligibleBranches b
                        where d.status = :open
                          and c.verificationStatus = :verified
                          and cu.enabled = true
                          and d.applicationOpeningDate <= :now
                          and d.applicationClosingDate >= :now
                          and b = :branchCode
                          and d.minCgpa <= :cgpa
                          and d.maxActiveBacklogs >= :activeBacklogs
                          and (d.eligibleGraduationYears is empty
                               or :graduationYear member of d.eligibleGraduationYears)
                        """, PlacementDrive.class)
                .setParameter("open", DriveStatus.OPEN)
                .setParameter("verified", CompanyVerificationStatus.VERIFIED)
                .setParameter("now", now)
                .setParameter("branchCode", authoritativeBranch.trim().toUpperCase(Locale.ROOT))
                .setParameter("cgpa", student.getCgpa())
                .setParameter("activeBacklogs", student.getActiveBacklogs())
                .setParameter("graduationYear", student.getGraduationYear())
                .getResultList();
    }

    /**
     * Loads only eligible candidate drive IDs without hydrating full PlacementDrive, Company, or User entities.
     */
    public List<Long> findCandidateOpenDriveIdsForEligibility(
            Student student,
            String authoritativeBranch,
            LocalDateTime now
    ) {
        if (authoritativeBranch == null
                || authoritativeBranch.isBlank()
                || student.getGraduationYear() == null
                || student.getCgpa() == null
                || student.getActiveBacklogs() == null) {
            return List.of();
        }
        return entityManager.createQuery("""
                        select distinct d.id
                        from PlacementDrive d
                        join d.company c
                        join c.user cu
                        join d.eligibleBranches b
                        where d.status = :open
                          and c.verificationStatus = :verified
                          and cu.enabled = true
                          and d.applicationOpeningDate <= :now
                          and d.applicationClosingDate >= :now
                          and b = :branchCode
                          and d.minCgpa <= :cgpa
                          and d.maxActiveBacklogs >= :activeBacklogs
                          and (d.eligibleGraduationYears is empty
                               or :graduationYear member of d.eligibleGraduationYears)
                        """, Long.class)
                .setParameter("open", DriveStatus.OPEN)
                .setParameter("verified", CompanyVerificationStatus.VERIFIED)
                .setParameter("now", now)
                .setParameter("branchCode", authoritativeBranch.trim().toUpperCase(Locale.ROOT))
                .setParameter("cgpa", student.getCgpa())
                .setParameter("activeBacklogs", student.getActiveBacklogs())
                .setParameter("graduationYear", student.getGraduationYear())
                .getResultList();
    }

    /**
     * Fetches required skill tokens for candidate drives in one scalar tuple query without entity hydration.
     */
    public Map<Long, List<String>> findRequiredSkillsByDriveIds(Collection<Long> driveIds) {
        if (driveIds == null || driveIds.isEmpty()) {
            return Map.of();
        }
        List<Tuple> rows = entityManager.createQuery("""
                        select d.id, rs
                        from PlacementDrive d
                        join d.requiredSkills rs
                        where d.id in :driveIds
                        """, Tuple.class)
                .setParameter("driveIds", driveIds)
                .getResultList();

        Map<Long, List<String>> skillsByDriveId = new LinkedHashMap<>();
        for (Tuple row : rows) {
            Long driveId = row.get(0, Long.class);
            String skill = row.get(1, String.class);
            if (driveId != null && skill != null && !skill.isBlank()) {
                skillsByDriveId.computeIfAbsent(driveId, k -> new ArrayList<>()).add(skill);
            }
        }
        return skillsByDriveId;
    }

    public List<RecentApplicationItem> findRecentApplicationsForStudent(Long studentId, int limit) {
        List<Tuple> rows = entityManager.createQuery("""
                        select
                            a.id,
                            d.id,
                            c.companyName,
                            d.jobTitle,
                            a.status,
                            a.appliedAt
                        from Application a
                        join a.drive d
                        join d.company c
                        where a.student.id = :studentId
                        order by a.appliedAt desc, a.id desc
                        """, Tuple.class)
                .setParameter("studentId", studentId)
                .setMaxResults(limit)
                .getResultList();

        return rows.stream()
                .map(r -> RecentApplicationItem.builder()
                        .applicationId(r.get(0, Long.class))
                        .driveId(r.get(1, Long.class))
                        .companyName(r.get(2, String.class))
                        .jobTitle(r.get(3, String.class))
                        .status(r.get(4, ApplicationStatus.class))
                        .appliedAt(r.get(5, LocalDateTime.class))
                        .build())
                .toList();
    }

    public List<UpcomingInterviewItem> findUpcomingInterviewsForStudent(
            Long studentId,
            LocalDateTime now,
            int limit
    ) {
        List<Tuple> rows = entityManager.createQuery("""
                        select
                            i.id,
                            a.id,
                            c.companyName,
                            d.jobTitle,
                            i.roundName,
                            i.roundNumber,
                            i.interviewType,
                            i.interviewMode,
                            i.scheduledAt,
                            i.durationMinutes,
                            i.meetingLink,
                            i.interviewLocation,
                            i.status
                        from Interview i
                        join i.application a
                        join a.drive d
                        join d.company c
                        where a.student.id = :studentId
                          and i.status in (:scheduled, :rescheduled)
                          and i.scheduledAt > :now
                        order by i.scheduledAt asc, i.id asc
                        """, Tuple.class)
                .setParameter("studentId", studentId)
                .setParameter("scheduled", InterviewStatus.SCHEDULED)
                .setParameter("rescheduled", InterviewStatus.RESCHEDULED)
                .setParameter("now", now)
                .setMaxResults(limit)
                .getResultList();

        return rows.stream()
                .map(r -> UpcomingInterviewItem.builder()
                        .interviewId(r.get(0, Long.class))
                        .applicationId(r.get(1, Long.class))
                        .companyName(r.get(2, String.class))
                        .jobTitle(r.get(3, String.class))
                        .roundName(r.get(4, String.class))
                        .roundNumber(r.get(5, Integer.class))
                        .interviewType(r.get(6, InterviewType.class))
                        .interviewMode(r.get(7, InterviewMode.class))
                        .scheduledAt(r.get(8, LocalDateTime.class))
                        .durationMinutes(r.get(9, Integer.class))
                        .meetingLink(r.get(10, String.class))
                        .interviewLocation(r.get(11, String.class))
                        .status(r.get(12, InterviewStatus.class))
                        .build())
                .toList();
    }

    public List<RecentNotificationItem> findRecentNotificationsForUser(Long userId, int limit) {
        List<Tuple> rows = entityManager.createQuery("""
                        select
                            n.id,
                            n.title,
                            n.message,
                            n.notificationType,
                            n.actionUrl,
                            n.read,
                            n.createdAt
                        from Notification n
                        where n.recipientUser.id = :userId
                        order by n.createdAt desc, n.id desc
                        """, Tuple.class)
                .setParameter("userId", userId)
                .setMaxResults(limit)
                .getResultList();

        return rows.stream()
                .map(r -> RecentNotificationItem.builder()
                        .notificationId(r.get(0, Long.class))
                        .title(r.get(1, String.class))
                        .message(r.get(2, String.class))
                        .notificationType(r.get(3, NotificationType.class))
                        .actionUrl(r.get(4, String.class))
                        .isRead(Boolean.TRUE.equals(r.get(5, Boolean.class)))
                        .createdAt(r.get(6, LocalDateTime.class))
                        .build())
                .toList();
    }

    public List<RecentOfferItem> findRecentOffersForStudent(
            Long studentId,
            LocalDateTime now,
            int limit
    ) {
        List<Tuple> rows = entityManager.createQuery("""
                        select
                            o.id,
                            a.id,
                            c.companyName,
                            o.jobTitle,
                            o.ctcLpa,
                            o.status,
                            o.offerReleaseDate,
                            o.offerExpiryDate,
                            o.expectedJoiningDate
                        from Offer o
                        join o.application a
                        join a.drive d
                        join d.company c
                        where a.student.id = :studentId
                          and o.status <> :draft
                        order by o.offerReleaseDate desc, o.id desc
                        """, Tuple.class)
                .setParameter("studentId", studentId)
                .setParameter("draft", OfferStatus.DRAFT)
                .setMaxResults(limit)
                .getResultList();

        return rows.stream()
                .map(r -> {
                    OfferStatus rawStatus = r.get(5, OfferStatus.class);
                    LocalDateTime expiry = r.get(7, LocalDateTime.class);
                    OfferStatus effectiveStatus = (rawStatus == OfferStatus.PENDING
                            && expiry != null && !now.isBefore(expiry))
                            ? OfferStatus.EXPIRED
                            : rawStatus;
                    return RecentOfferItem.builder()
                            .offerId(r.get(0, Long.class))
                            .applicationId(r.get(1, Long.class))
                            .companyName(r.get(2, String.class))
                            .jobTitle(r.get(3, String.class))
                            .ctcLpa(r.get(4, BigDecimal.class))
                            .status(effectiveStatus)
                            .offerReleaseDate(r.get(6, LocalDateTime.class))
                            .offerExpiryDate(expiry)
                            .expectedJoiningDate(r.get(8, LocalDate.class))
                            .build();
                })
                .toList();
    }

    // --- Company Aggregates ---

    public DriveStats fetchCompanyDriveStats(Long companyId) {
        Tuple t = entityManager.createQuery("""
                        select
                            count(d.id),
                            count(case when d.status = :open then 1 end),
                            count(case when d.status = :draft then 1 end),
                            count(case when d.status = :closed then 1 end),
                            count(case when d.status = :completed then 1 end),
                            count(case when d.status = :cancelled then 1 end)
                        from PlacementDrive d
                        where d.company.id = :companyId
                        """, Tuple.class)
                .setParameter("companyId", companyId)
                .setParameter("open", DriveStatus.OPEN)
                .setParameter("draft", DriveStatus.DRAFT)
                .setParameter("closed", DriveStatus.CLOSED)
                .setParameter("completed", DriveStatus.COMPLETED)
                .setParameter("cancelled", DriveStatus.CANCELLED)
                .getSingleResult();

        return DriveStats.builder()
                .totalDrivesCreated(toLong(t.get(0)))
                .openDrives(toLong(t.get(1)))
                .draftDrives(toLong(t.get(2)))
                .closedDrives(toLong(t.get(3)))
                .completedDrives(toLong(t.get(4)))
                .cancelledDrives(toLong(t.get(5)))
                .build();
    }

    public ApplicationStats fetchCompanyApplicationStats(Long companyId) {
        Tuple t = entityManager.createQuery("""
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
                        where a.drive.company.id = :companyId
                        """, Tuple.class)
                .setParameter("companyId", companyId)
                .setParameter("applied", ApplicationStatus.APPLIED)
                .setParameter("underReview", ApplicationStatus.UNDER_REVIEW)
                .setParameter("shortlisted", ApplicationStatus.SHORTLISTED)
                .setParameter("rejected", ApplicationStatus.REJECTED)
                .setParameter("selected", ApplicationStatus.SELECTED)
                .setParameter("withdrawn", ApplicationStatus.WITHDRAWN)
                .setParameter("cancelled", ApplicationStatus.CANCELLED)
                .getSingleResult();

        return ApplicationStats.builder()
                .totalApplicationsReceived(toLong(t.get(0)))
                .applied(toLong(t.get(1)))
                .underReview(toLong(t.get(2)))
                .shortlisted(toLong(t.get(3)))
                .rejected(toLong(t.get(4)))
                .selected(toLong(t.get(5)))
                .withdrawn(toLong(t.get(6)))
                .cancelled(toLong(t.get(7)))
                .build();
    }

    public InterviewStats fetchCompanyInterviewStats(Long companyId, LocalDateTime now) {
        Tuple t = entityManager.createQuery("""
                        select
                            count(i.id),
                            count(case when i.status in (:scheduled, :rescheduled) and i.scheduledAt > :now then 1 end),
                            count(case when i.status in (:scheduled, :rescheduled) and i.scheduledAt <= :now then 1 end),
                            count(case when i.status = :completed then 1 end),
                            count(case when i.status = :cancelled then 1 end),
                            count(case when i.status = :noShow then 1 end)
                        from Interview i
                        where i.application.drive.company.id = :companyId
                        """, Tuple.class)
                .setParameter("companyId", companyId)
                .setParameter("scheduled", InterviewStatus.SCHEDULED)
                .setParameter("rescheduled", InterviewStatus.RESCHEDULED)
                .setParameter("completed", InterviewStatus.COMPLETED)
                .setParameter("cancelled", InterviewStatus.CANCELLED)
                .setParameter("noShow", InterviewStatus.NO_SHOW)
                .setParameter("now", now)
                .getSingleResult();

        return InterviewStats.builder()
                .totalInterviews(toLong(t.get(0)))
                .upcomingInterviews(toLong(t.get(1)))
                .overdueInterviews(toLong(t.get(2)))
                .completedInterviews(toLong(t.get(3)))
                .cancelledInterviews(toLong(t.get(4)))
                .noShowInterviews(toLong(t.get(5)))
                .build();
    }

    public OfferStats fetchCompanyOfferStats(Long companyId, LocalDateTime now) {
        Tuple t = entityManager.createQuery("""
                        select
                            count(o.id),
                            count(case when o.status = :draft then 1 end),
                            count(case when o.status = :pending and o.offerExpiryDate > :now then 1 end),
                            count(case when o.status = :accepted then 1 end),
                            count(case when o.status = :rejected then 1 end),
                            count(case when o.status = :expired
                                          or (o.status = :pending and o.offerExpiryDate <= :now) then 1 end),
                            count(case when o.status = :withdrawn then 1 end),
                            count(case when o.status <> :draft then 1 end)
                        from Offer o
                        where o.application.drive.company.id = :companyId
                        """, Tuple.class)
                .setParameter("companyId", companyId)
                .setParameter("draft", OfferStatus.DRAFT)
                .setParameter("pending", OfferStatus.PENDING)
                .setParameter("accepted", OfferStatus.ACCEPTED)
                .setParameter("rejected", OfferStatus.REJECTED)
                .setParameter("expired", OfferStatus.EXPIRED)
                .setParameter("withdrawn", OfferStatus.WITHDRAWN)
                .setParameter("now", now)
                .getSingleResult();

        return OfferStats.builder()
                .totalOffers(toLong(t.get(0)))
                .totalOffersIssued(toLong(t.get(7)))
                .draft(toLong(t.get(1)))
                .pending(toLong(t.get(2)))
                .accepted(toLong(t.get(3)))
                .rejected(toLong(t.get(4)))
                .expired(toLong(t.get(5)))
                .withdrawn(toLong(t.get(6)))
                .build();
    }

    public record BranchStudentAggregate(
            StudentStatistics studentStatistics,
            long eligibleStudents
    ) {
    }

    public long countDistinctSelectedCandidatesForCompany(Long companyId) {
        Long count = entityManager.createQuery("""
                        select count(distinct a.student.id)
                        from Application a
                        where a.drive.company.id = :companyId
                          and a.status = :selected
                        """, Long.class)
                .setParameter("companyId", companyId)
                .setParameter("selected", ApplicationStatus.SELECTED)
                .getSingleResult();
        return count != null ? count : 0L;
    }

    private long toLong(Object val) {
        return val instanceof Number number ? number.longValue() : 0L;
    }
}
