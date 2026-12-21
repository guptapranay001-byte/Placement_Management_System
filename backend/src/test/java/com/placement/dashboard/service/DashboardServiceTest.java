package com.placement.dashboard.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.dashboard.dto.AdminDashboardResponse;
import com.placement.dashboard.dto.AdminDashboardResponse.*;
import com.placement.dashboard.dto.BranchAdminDashboardResponse;
import com.placement.dashboard.dto.BranchAdminDashboardResponse.BranchDriveStatistics;
import com.placement.dashboard.dto.CompanyDashboardResponse;
import com.placement.dashboard.dto.StudentDashboardResponse;
import com.placement.dashboard.repository.DashboardQueryRepository;
import com.placement.dashboard.repository.DashboardQueryRepository.BranchStudentAggregate;
import com.placement.placement.dto.DriveEligibilityResponse;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.service.DriveEligibilityCalculator;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private DashboardQueryRepository dashboardQueryRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private DriveEligibilityCalculator eligibilityCalculator;
    @Mock
    private BranchAccessService branchAccessService;

    private DashboardService dashboardService;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(
                dashboardQueryRepository,
                studentRepository,
                companyRepository,
                eligibilityCalculator,
                branchAccessService,
                FIXED_CLOCK
        );
    }

    @Test
    void adminDashboard_computesPlacementRateAndPackageSummaryCorrectly() {
        LocalDateTime now = LocalDateTime.now(FIXED_CLOCK);

        when(dashboardQueryRepository.fetchAdminStudentStatisticsWithEligible()).thenReturn(
                new BranchStudentAggregate(
                        StudentStatistics.builder()
                                .totalRegisteredStudents(12)
                                .verifiedStudents(10)
                                .pendingVerificationStudents(2)
                                .rejectedStudents(0)
                                .placedStudents(3)
                                .unplacedStudents(7)
                                .optedOutStudents(2)
                                .build(),
                        8L
                )
        );
        when(dashboardQueryRepository.fetchAdminCompanyStatistics()).thenReturn(
                CompanyStatistics.builder().totalCompanies(5).verifiedCompanies(4).pendingVerificationCompanies(1).rejectedCompanies(0).build()
        );
        when(dashboardQueryRepository.fetchAdminDriveStatistics()).thenReturn(
                PlacementDriveStatistics.builder().totalDrives(6).openDrives(2).draftDrives(1).closedDrives(2).completedDrives(1).cancelledDrives(0).build()
        );
        when(dashboardQueryRepository.fetchAdminApplicationStatistics()).thenReturn(
                ApplicationStatistics.builder().totalApplications(20).applied(5).underReview(4).shortlisted(4).rejected(3).selected(3).withdrawn(1).build()
        );
        when(dashboardQueryRepository.fetchAdminInterviewStatistics()).thenReturn(
                InterviewStatistics.builder().totalInterviews(10).scheduled(3).rescheduled(1).completed(5).cancelled(1).noShow(0).build()
        );
        when(dashboardQueryRepository.fetchAdminOfferStatistics(now)).thenReturn(
                OfferStatistics.builder().totalOffers(5).draft(0).pending(1).accepted(4).rejected(0).expired(0).withdrawn(0).build()
        );
        // 3 distinct placed students with highest accepted packages (even though 4 offers were accepted)
        when(dashboardQueryRepository.fetchDistinctPlacedStudentPackagesAscending()).thenReturn(
                List.of(new BigDecimal("10.00"), new BigDecimal("14.00"), new BigDecimal("21.00"))
        );

        AdminDashboardResponse response = dashboardService.getAdminDashboard();

        assertThat(response.getPlacementStatistics().getTotalEligibleStudents()).isEqualTo(8L);
        assertThat(response.getPlacementStatistics().getTotalPlacedStudents()).isEqualTo(3L);
        assertThat(response.getPlacementStatistics().getPlacementPercentage()).isEqualByComparingTo("37.50");
        assertThat(response.getPlacementStatistics().getAveragePackage()).isEqualByComparingTo("15.00");
        assertThat(response.getPlacementStatistics().getHighestPackage()).isEqualByComparingTo("21.00");
        assertThat(response.getPlacementStatistics().getLowestPackage()).isEqualByComparingTo("10.00");
        assertThat(response.getPlacementStatistics().getAcceptedOffersCount()).isEqualTo(4L);
    }

    @Test
    void adminDashboard_handlesEmptyDatabaseGracefullyWithoutDivisionByZero() {
        LocalDateTime now = LocalDateTime.now(FIXED_CLOCK);

        when(dashboardQueryRepository.fetchAdminStudentStatisticsWithEligible())
                .thenReturn(new BranchStudentAggregate(StudentStatistics.builder().build(), 0L));
        when(dashboardQueryRepository.fetchAdminCompanyStatistics()).thenReturn(CompanyStatistics.builder().build());
        when(dashboardQueryRepository.fetchAdminDriveStatistics()).thenReturn(PlacementDriveStatistics.builder().build());
        when(dashboardQueryRepository.fetchAdminApplicationStatistics()).thenReturn(ApplicationStatistics.builder().build());
        when(dashboardQueryRepository.fetchAdminInterviewStatistics()).thenReturn(InterviewStatistics.builder().build());
        when(dashboardQueryRepository.fetchAdminOfferStatistics(now)).thenReturn(OfferStatistics.builder().build());
        when(dashboardQueryRepository.fetchDistinctPlacedStudentPackagesAscending()).thenReturn(List.of());

        AdminDashboardResponse response = dashboardService.getAdminDashboard();

        assertThat(response.getPlacementStatistics().getPlacementPercentage()).isEqualByComparingTo("0.00");
        assertThat(response.getPlacementStatistics().getAveragePackage()).isEqualByComparingTo("0.00");
        assertThat(response.getPlacementStatistics().getHighestPackage()).isEqualByComparingTo("0.00");
        assertThat(response.getPlacementStatistics().getLowestPackage()).isEqualByComparingTo("0.00");
    }

    @Test
    void studentDashboard_countsEligibleDrivesForVerifiedUnplacedAndZeroForPlaced() {
        LocalDateTime now = LocalDateTime.now(FIXED_CLOCK);

        User studentUser = new User();
        studentUser.setId(10L);
        studentUser.setEmail("student.it27@jecrc.ac.in");
        studentUser.setRole(UserRole.STUDENT);
        studentUser.setBranch(DepartmentBranch.IT);

        Student unplacedVerified = new Student();
        unplacedVerified.setId(100L);
        unplacedVerified.setUser(studentUser);
        unplacedVerified.setBranch("IT");
        unplacedVerified.setGraduationYear(2027);
        unplacedVerified.setCgpa(new BigDecimal("8.50"));
        unplacedVerified.setActiveBacklogs(0);
        unplacedVerified.setSkills(java.util.Set.of("Java"));
        unplacedVerified.setProfileCompletionPercentage(90);
        unplacedVerified.setVerificationStatus(VerificationStatus.VERIFIED);
        unplacedVerified.setPlacementStatus(PlacementStatus.UNPLACED);

        when(studentRepository.findDetailedByUserId(10L)).thenReturn(Optional.of(unplacedVerified));
        when(dashboardQueryRepository.countCurrentlyOpenDrivesForBranch("IT", now)).thenReturn(4L);
        when(dashboardQueryRepository.findCandidateOpenDriveIdsForEligibility(unplacedVerified, "IT", now))
                .thenReturn(List.of(1L, 2L));
        when(dashboardQueryRepository.findRequiredSkillsByDriveIds(List.of(1L, 2L)))
                .thenReturn(java.util.Map.of(1L, List.of("Java"), 2L, List.of("Rust")));
        when(eligibilityCalculator.areRequiredSkillsSatisfied(unplacedVerified.getSkills(), List.of("Java")))
                .thenReturn(true);
        when(eligibilityCalculator.areRequiredSkillsSatisfied(unplacedVerified.getSkills(), List.of("Rust")))
                .thenReturn(false);
        when(dashboardQueryRepository.fetchStudentApplicationStats(100L))
                .thenReturn(StudentDashboardResponse.ApplicationOverview.builder().totalApplications(1).applied(1).build());
        when(dashboardQueryRepository.fetchStudentInterviewStats(100L, now))
                .thenReturn(StudentDashboardResponse.InterviewOverview.builder().totalInterviews(1).upcomingInterviews(1).build());
        when(dashboardQueryRepository.fetchStudentOfferStats(100L, now))
                .thenReturn(StudentDashboardResponse.OfferOverview.builder().totalReceivedOffers(0).build());
        when(dashboardQueryRepository.findRecentApplicationsForStudent(100L, 5)).thenReturn(List.of());
        when(dashboardQueryRepository.findUpcomingInterviewsForStudent(100L, now, 5)).thenReturn(List.of());
        when(dashboardQueryRepository.findRecentNotificationsForUser(10L, 5)).thenReturn(List.of());
        when(dashboardQueryRepository.findRecentOffersForStudent(100L, now, 5)).thenReturn(List.of());

        StudentDashboardResponse res = dashboardService.getStudentDashboard(10L);
        assertThat(res.getPlacementDrives().getTotalCurrentlyOpenDrives()).isEqualTo(4L);
        assertThat(res.getPlacementDrives().getTotalEligibleDrives()).isEqualTo(1L);
        assertThat(res.getProfile().getProfileCompletionPercentage()).isEqualTo(90);

        // Already PLACED students are never eligible for additional open drives
        unplacedVerified.setPlacementStatus(PlacementStatus.PLACED);
        reset(eligibilityCalculator);
        StudentDashboardResponse placedRes = dashboardService.getStudentDashboard(10L);
        assertThat(placedRes.getPlacementDrives().getTotalEligibleDrives()).isZero();
        verifyNoInteractions(eligibilityCalculator);

        // Student without a valid branch fails closed to 0 counts
        studentUser.setBranch(null);
        studentUser.setEmail("legacy@college.edu");
        unplacedVerified.setBranch("AI");
        unplacedVerified.setPlacementStatus(PlacementStatus.UNPLACED);
        StudentDashboardResponse noBranchRes = dashboardService.getStudentDashboard(10L);
        assertThat(noBranchRes.getPlacementDrives().getTotalCurrentlyOpenDrives()).isZero();
        assertThat(noBranchRes.getPlacementDrives().getTotalEligibleDrives()).isZero();
    }

    @Test
    void companyDashboard_computesHiringConversionAndOfferAcceptanceRates() {
        LocalDateTime now = LocalDateTime.now(FIXED_CLOCK);

        Company company = new Company();
        company.setId(5L);
        company.setCompanyName("Acme Corp");
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        company.setIndustry("Software");
        company.setLocation("Bengaluru");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail("hr@acme.com");
        RecruiterInfo recruiter = new RecruiterInfo();
        recruiter.setName("Meera");
        recruiter.setEmail("meera@acme.com");
        company.setRecruiterInfo(recruiter);

        when(companyRepository.findDetailedByUserId(20L)).thenReturn(Optional.of(company));
        when(dashboardQueryRepository.fetchCompanyDriveStats(5L))
                .thenReturn(CompanyDashboardResponse.DriveStats.builder().totalDrivesCreated(2).openDrives(1).closedDrives(1).build());
        when(dashboardQueryRepository.fetchCompanyApplicationStats(5L))
                .thenReturn(CompanyDashboardResponse.ApplicationStats.builder().totalApplicationsReceived(25).selected(4).build());
        when(dashboardQueryRepository.fetchCompanyInterviewStats(5L, now))
                .thenReturn(CompanyDashboardResponse.InterviewStats.builder().totalInterviews(12).completedInterviews(8).build());
        // 5 total offer rows: 1 DRAFT + 4 released offers (3 ACCEPTED, 1 EXPIRED)
        when(dashboardQueryRepository.fetchCompanyOfferStats(5L, now))
                .thenReturn(CompanyDashboardResponse.OfferStats.builder()
                        .totalOffers(5).totalOffersIssued(4).draft(1).accepted(3).expired(1).build());
        when(dashboardQueryRepository.countDistinctSelectedCandidatesForCompany(5L)).thenReturn(4L);

        CompanyDashboardResponse res = dashboardService.getCompanyDashboard(20L);

        assertThat(res.getCompanyInfo().getCompanyName()).isEqualTo("Acme Corp");
        assertThat(res.getHiringMetrics().getTotalSelectedCandidates()).isEqualTo(4L);
        assertThat(res.getHiringMetrics().getTotalAcceptedOffers()).isEqualTo(3L);
        // Acceptance rate = 3 / 4 released offers = 75.00%
        assertThat(res.getHiringMetrics().getOfferAcceptanceRate()).isEqualByComparingTo("75.00");
        // Conversion rate = 3 / 25 total applications = 12.00%
        assertThat(res.getHiringMetrics().getHiringConversionRate()).isEqualByComparingTo("12.00");
    }

    @Test
    void studentAndCompanyDashboard_throwNotFoundWhenProfileMissing() {
        when(studentRepository.findDetailedByUserId(999L)).thenReturn(Optional.empty());
        when(companyRepository.findDetailedByUserId(888L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> dashboardService.getStudentDashboard(999L))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> dashboardService.getCompanyDashboard(888L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void branchAdminDashboard_usesAuthoritativeBranchScopeAndComputesBranchKpis() {
        LocalDateTime now = LocalDateTime.now(FIXED_CLOCK);

        when(branchAccessService.requireAssignedBranch(77L)).thenReturn(DepartmentBranch.CSAI);
        when(dashboardQueryRepository.fetchBranchStudentStatisticsWithEligible("CSAI"))
                .thenReturn(new BranchStudentAggregate(
                        StudentStatistics.builder()
                                .totalRegisteredStudents(6)
                                .verifiedStudents(5)
                                .pendingVerificationStudents(1)
                                .rejectedStudents(0)
                                .placedStudents(2)
                                .unplacedStudents(3)
                                .optedOutStudents(1)
                                .build(),
                        4L
                ));
        when(dashboardQueryRepository.fetchDistinctPlacedStudentPackagesAscendingForBranch("CSAI"))
                .thenReturn(List.of(new BigDecimal("11.00"), new BigDecimal("19.00")));
        when(dashboardQueryRepository.countAcceptedOffersForBranch("CSAI")).thenReturn(2L);
        when(dashboardQueryRepository.fetchBranchDriveStatistics("CSAI", now))
                .thenReturn(BranchDriveStatistics.builder()
                        .totalAccessibleDrives(5)
                        .openDrives(2)
                        .currentlyOpenDrives(1)
                        .draftDrives(1)
                        .closedDrives(1)
                        .completedDrives(1)
                        .cancelledDrives(0)
                        .build());

        BranchAdminDashboardResponse res = dashboardService.getBranchAdminDashboard(77L);

        assertThat(res.getAssignedBranch()).isEqualTo("CSAI");
        assertThat(res.getAssignedBranchName()).isEqualTo("Computer Science & Artificial Intelligence");
        assertThat(res.getStudentStatistics().getTotalRegisteredStudents()).isEqualTo(6L);
        assertThat(res.getPlacementStatistics().getTotalEligibleStudents()).isEqualTo(4L);
        assertThat(res.getPlacementStatistics().getTotalPlacedStudents()).isEqualTo(2L);
        assertThat(res.getPlacementStatistics().getPlacementPercentage()).isEqualByComparingTo("50.00");
        assertThat(res.getPlacementStatistics().getAveragePackage()).isEqualByComparingTo("15.00");
        assertThat(res.getPlacementStatistics().getHighestPackage()).isEqualByComparingTo("19.00");
        assertThat(res.getPlacementStatistics().getLowestPackage()).isEqualByComparingTo("11.00");
        assertThat(res.getDriveStatistics().getTotalAccessibleDrives()).isEqualTo(5L);
        assertThat(res.getDriveStatistics().getCurrentlyOpenDrives()).isEqualTo(1L);
    }
}
