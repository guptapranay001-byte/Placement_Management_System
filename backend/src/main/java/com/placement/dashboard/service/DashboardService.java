package com.placement.dashboard.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.company.entity.Company;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.dashboard.dto.AdminDashboardResponse;
import com.placement.dashboard.dto.AdminDashboardResponse.OfferStatistics;
import com.placement.dashboard.dto.AdminDashboardResponse.PlacementStatistics;
import com.placement.dashboard.dto.AdminDashboardResponse.StudentStatistics;
import com.placement.dashboard.dto.CompanyDashboardResponse;
import com.placement.dashboard.dto.CompanyDashboardResponse.CompanyInfo;
import com.placement.dashboard.dto.CompanyDashboardResponse.HiringMetrics;
import com.placement.dashboard.dto.CompanyDashboardResponse.OfferStats;
import com.placement.dashboard.dto.StudentDashboardResponse;
import com.placement.dashboard.dto.StudentDashboardResponse.DriveOverview;
import com.placement.dashboard.dto.StudentDashboardResponse.ProfileOverview;
import com.placement.dashboard.repository.DashboardQueryRepository;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.service.DriveEligibilityCalculator;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Role-scoped dashboard aggregation service for ADMIN, STUDENT, and COMPANY dashboards.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final int PREVIEW_LIST_LIMIT = 5;

    private final DashboardQueryRepository dashboardQueryRepository;
    private final StudentRepository studentRepository;
    private final CompanyRepository companyRepository;
    private final DriveEligibilityCalculator eligibilityCalculator;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AdminDashboardResponse getAdminDashboard() {
        LocalDateTime currentNow = LocalDateTime.now(clock);

        StudentStatistics studentStats = dashboardQueryRepository.fetchAdminStudentStatistics();
        long eligibleStudents = dashboardQueryRepository.fetchAdminEligibleStudentCount();
        long placedStudents = studentStats.getPlacedStudents();

        OfferStatistics offerStats = dashboardQueryRepository.fetchAdminOfferStatistics(currentNow);
        List<BigDecimal> packagesAsc = dashboardQueryRepository.fetchDistinctPlacedStudentPackagesAscending();
        PackageSummaryCalculator.PackageStats pkgSummary = PackageSummaryCalculator.summarizeAscending(packagesAsc);

        PlacementStatistics placementStats = PlacementStatistics.builder()
                .totalEligibleStudents(eligibleStudents)
                .totalPlacedStudents(placedStudents)
                .placementPercentage(PackageSummaryCalculator.calculatePercentage(placedStudents, eligibleStudents))
                .averagePackage(pkgSummary.average())
                .highestPackage(pkgSummary.highest())
                .lowestPackage(pkgSummary.lowest())
                .acceptedOffersCount(offerStats.getAccepted())
                .build();

        return AdminDashboardResponse.builder()
                .studentStatistics(studentStats)
                .companyStatistics(dashboardQueryRepository.fetchAdminCompanyStatistics())
                .driveStatistics(dashboardQueryRepository.fetchAdminDriveStatistics())
                .applicationStatistics(dashboardQueryRepository.fetchAdminApplicationStatistics())
                .interviewStatistics(dashboardQueryRepository.fetchAdminInterviewStatistics())
                .offerStatistics(offerStats)
                .placementStatistics(placementStats)
                .build();
    }

    @Transactional(readOnly = true)
    public StudentDashboardResponse getStudentDashboard(Long userId) {
        LocalDateTime currentNow = LocalDateTime.now(clock);
        Student student = studentRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found for user id: " + userId
                ));

        DepartmentBranch authoritativeBranch = DriveEligibilityCalculator.resolveAuthoritativeStudentBranch(student);
        long openDrivesCount = authoritativeBranch != null
                ? dashboardQueryRepository.countCurrentlyOpenDrivesForBranch(authoritativeBranch.getCode(), currentNow)
                : 0L;
        long eligibleDrivesCount = authoritativeBranch != null
                ? countEligibleOpenDrives(student, authoritativeBranch.getCode(), currentNow)
                : 0L;

        ProfileOverview profileOverview = ProfileOverview.builder()
                .studentId(student.getId())
                .profileCompletionPercentage(
                        student.getProfileCompletionPercentage() != null
                                ? student.getProfileCompletionPercentage()
                                : 0
                )
                .verificationStatus(student.getVerificationStatus())
                .placementStatus(student.getPlacementStatus())
                .build();

        DriveOverview driveOverview = DriveOverview.builder()
                .totalCurrentlyOpenDrives(openDrivesCount)
                .totalEligibleDrives(eligibleDrivesCount)
                .build();

        return StudentDashboardResponse.builder()
                .profile(profileOverview)
                .applications(dashboardQueryRepository.fetchStudentApplicationStats(student.getId()))
                .interviews(dashboardQueryRepository.fetchStudentInterviewStats(student.getId(), currentNow))
                .offers(dashboardQueryRepository.fetchStudentOfferStats(student.getId(), currentNow))
                .placementDrives(driveOverview)
                .recentApplications(
                        dashboardQueryRepository.findRecentApplicationsForStudent(student.getId(), PREVIEW_LIST_LIMIT)
                )
                .upcomingInterviews(
                        dashboardQueryRepository.findUpcomingInterviewsForStudent(
                                student.getId(), currentNow, PREVIEW_LIST_LIMIT
                        )
                )
                .recentNotifications(
                        dashboardQueryRepository.findRecentNotificationsForUser(userId, PREVIEW_LIST_LIMIT)
                )
                .recentOffers(
                        dashboardQueryRepository.findRecentOffersForStudent(
                                student.getId(), currentNow, PREVIEW_LIST_LIMIT
                        )
                )
                .build();
    }

    @Transactional(readOnly = true)
    public CompanyDashboardResponse getCompanyDashboard(Long userId) {
        LocalDateTime currentNow = LocalDateTime.now(clock);
        Company company = companyRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Company profile not found for user id: " + userId
                ));

        RecruiterInfo recruiter = company.getRecruiterInfo();
        CompanyInfo companyInfo = CompanyInfo.builder()
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .verificationStatus(company.getVerificationStatus())
                .industry(company.getIndustry())
                .location(company.getLocation())
                .companySize(company.getCompanySize())
                .website(company.getWebsite())
                .description(company.getDescription())
                .contactEmail(company.getContactEmail())
                .contactNumber(company.getContactNumber())
                .logoUrl(company.getLogoUrl())
                .recruiterName(recruiter != null ? recruiter.getName() : null)
                .recruiterEmail(recruiter != null ? recruiter.getEmail() : null)
                .build();

        var driveStats = dashboardQueryRepository.fetchCompanyDriveStats(company.getId());
        var applicationStats = dashboardQueryRepository.fetchCompanyApplicationStats(company.getId());
        var interviewStats = dashboardQueryRepository.fetchCompanyInterviewStats(company.getId(), currentNow);
        OfferStats offerStats = dashboardQueryRepository.fetchCompanyOfferStats(company.getId(), currentNow);
        long selectedCandidates = dashboardQueryRepository.countDistinctSelectedCandidatesForCompany(company.getId());

        long releasedOffers = offerStats.getTotalOffersIssued() - offerStats.getDraft();
        long acceptedOffers = offerStats.getAccepted();

        HiringMetrics hiringMetrics = HiringMetrics.builder()
                .totalSelectedCandidates(selectedCandidates)
                .totalAcceptedOffers(acceptedOffers)
                .offerAcceptanceRate(PackageSummaryCalculator.calculatePercentage(acceptedOffers, releasedOffers))
                .hiringConversionRate(
                        PackageSummaryCalculator.calculatePercentage(
                                acceptedOffers, applicationStats.getTotalApplicationsReceived()
                        )
                )
                .build();

        return CompanyDashboardResponse.builder()
                .companyInfo(companyInfo)
                .placementDrives(driveStats)
                .applications(applicationStats)
                .interviews(interviewStats)
                .offers(offerStats)
                .hiringMetrics(hiringMetrics)
                .build();
    }

    private long countEligibleOpenDrives(Student student, String authoritativeBranch, LocalDateTime currentNow) {
        if (student.getVerificationStatus() != VerificationStatus.VERIFIED
                || student.getPlacementStatus() != PlacementStatus.UNPLACED) {
            return 0L;
        }
        List<PlacementDrive> candidates = dashboardQueryRepository.findCandidateOpenDrivesForEligibility(
                student, authoritativeBranch, currentNow
        );
        return candidates.stream()
                .filter(drive -> eligibilityCalculator.evaluate(student, drive, currentNow).isEligible())
                .count();
    }
}
