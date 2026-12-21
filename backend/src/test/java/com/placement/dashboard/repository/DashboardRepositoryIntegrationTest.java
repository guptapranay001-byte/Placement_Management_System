package com.placement.dashboard.repository;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.dashboard.dto.AnalyticsFilter;
import com.placement.dashboard.repository.AnalyticsQueryRepository.GroupedPlacementRow;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DashboardQueryRepository.class, AnalyticsQueryRepository.class})
class DashboardRepositoryIntegrationTest {

    @Autowired
    private DashboardQueryRepository dashboardQueryRepository;
    @Autowired
    private AnalyticsQueryRepository analyticsQueryRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private InterviewRepository interviewRepository;
    @Autowired
    private OfferRepository offerRepository;

    @Test
    void emptyDatabase_returnsSafeZerosAcrossDashboardsAndAnalytics() {
        LocalDateTime now = LocalDateTime.now();

        assertThat(dashboardQueryRepository.fetchAdminStudentStatistics().getTotalRegisteredStudents()).isZero();
        assertThat(dashboardQueryRepository.fetchAdminOfferStatistics(now).getTotalOffers()).isZero();
        assertThat(dashboardQueryRepository.fetchDistinctPlacedStudentPackagesAscending()).isEmpty();
        assertThat(analyticsQueryRepository.fetchStudentPlacementTotals(new AnalyticsFilter(null, null, null, null, null, null)).totalRegistered())
                .isZero();
        assertThat(analyticsQueryRepository.fetchMonthlyApplications(new AnalyticsFilter(null, null, null, null, null, null)))
                .isEmpty();
    }

    @Test
    void aggregatesDeduplicateMultipleAcceptedOffersHandleExpiredOffersAndIsolateEntities() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 20, 12, 0);

        Student s1 = createStudent("s1.dash@college.edu", "S1", "23BCON701", "CSE", 2027, VerificationStatus.VERIFIED, PlacementStatus.PLACED);
        Student s2 = createStudent("s2.dash@college.edu", "S2", "23BCON702", "CSE", 2027, VerificationStatus.VERIFIED, PlacementStatus.UNPLACED);
        Student s3OptOut = createStudent("s3.dash@college.edu", "S3", "23BCON703", "IT", 2026, VerificationStatus.VERIFIED, PlacementStatus.OPTED_OUT);
        Student s4PendingVerify = createStudent("s4.dash@college.edu", "S4", "23BCON704", "IT", 2027, VerificationStatus.PENDING, PlacementStatus.UNPLACED);

        Company acme = createCompany("hr@acme-dash.com", "Acme Dash", CompanyVerificationStatus.VERIFIED);
        Company beta = createCompany("hr@beta-dash.com", "Beta Dash", CompanyVerificationStatus.VERIFIED);

        PlacementDrive acmeOpen = createDrive(acme, "SDE 1", DriveStatus.OPEN, now.minusDays(1), now.plusDays(5));
        PlacementDrive acmeCancelled = createDrive(acme, "Cancelled Role", DriveStatus.CANCELLED, now.minusDays(1), now.plusDays(5));
        PlacementDrive betaOpen = createDrive(beta, "Analyst", DriveStatus.OPEN, now.minusDays(1), now.plusDays(5));

        Application a1 = createApp(s1, acmeOpen, ApplicationStatus.SELECTED);
        Application a2 = createApp(s1, betaOpen, ApplicationStatus.SELECTED);
        Application a3 = createApp(s2, acmeOpen, ApplicationStatus.SHORTLISTED);

        createInterview(a1, 1, InterviewStatus.COMPLETED, now.minusDays(2));
        createInterview(a3, 1, InterviewStatus.SCHEDULED, now.plusDays(2));

        // Same student (s1) has TWO accepted offers -> package analytics must take MAX (20.00) once, ignoring null/other non-accepted CTC
        createOffer(a1, OfferStatus.ACCEPTED, new BigDecimal("14.00"), now.minusDays(1), now.plusDays(5), now.minusHours(2));
        createOffer(a2, OfferStatus.ACCEPTED, new BigDecimal("20.00"), now.minusDays(1), now.plusDays(5), now.minusHours(1));

        // s2 holds a PENDING offer whose deadline already passed -> must be counted as EXPIRED before scheduler runs
        createOffer(a3, OfferStatus.PENDING, new BigDecimal("35.00"), now.minusDays(3), now.minusHours(1), null);

        var adminStudentAggregate = dashboardQueryRepository.fetchAdminStudentStatisticsWithEligible();
        var adminStudentStats = adminStudentAggregate.studentStatistics();
        assertThat(adminStudentStats.getTotalRegisteredStudents()).isEqualTo(4L);
        assertThat(adminStudentStats.getPlacedStudents()).isEqualTo(1L);
        assertThat(adminStudentStats.getOptedOutStudents()).isEqualTo(1L);
        assertThat(adminStudentAggregate.eligibleStudents()).isEqualTo(2L);

        var adminOfferStats = dashboardQueryRepository.fetchAdminOfferStatistics(now);
        assertThat(adminOfferStats.getAccepted()).isEqualTo(2L);
        assertThat(adminOfferStats.getPending()).isZero();
        assertThat(adminOfferStats.getExpired()).isEqualTo(1L);

        // Excluded cancelled drive from currently open drives
        assertThat(dashboardQueryRepository.countCurrentlyOpenDrives(now)).isEqualTo(2L);

        // Per-student package collapse: 1 value [20.00], NOT [14.00, 20.00]
        List<BigDecimal> pkgs = dashboardQueryRepository.fetchDistinctPlacedStudentPackagesAscending();
        assertThat(pkgs).containsExactly(new BigDecimal("20.00"));

        // Company dashboard isolation check: Acme vs Beta
        assertThat(dashboardQueryRepository.fetchCompanyApplicationStats(acme.getId()).getTotalApplicationsReceived()).isEqualTo(2L);
        assertThat(dashboardQueryRepository.fetchCompanyApplicationStats(beta.getId()).getTotalApplicationsReceived()).isEqualTo(1L);
        assertThat(dashboardQueryRepository.fetchCompanyOfferStats(acme.getId(), now).getExpired()).isEqualTo(1L);
        assertThat(dashboardQueryRepository.fetchCompanyOfferStats(beta.getId(), now).getExpired()).isZero();

        // Student dashboard isolation: s2 does not see s1 offers/interviews
        assertThat(dashboardQueryRepository.fetchStudentOfferStats(s2.getId(), now).getExpiredOffers()).isEqualTo(1L);
        assertThat(dashboardQueryRepository.fetchStudentOfferStats(s2.getId(), now).getAcceptedOffers()).isZero();
        assertThat(dashboardQueryRepository.findUpcomingInterviewsForStudent(s2.getId(), now, 5)).hasSize(1);
        assertThat(dashboardQueryRepository.findUpcomingInterviewsForStudent(s1.getId(), now, 5)).isEmpty();

        // Branch analytics
        List<GroupedPlacementRow<String>> branches = analyticsQueryRepository.fetchPlacementGroupedByBranch(
                new AnalyticsFilter(null, null, null, null, null, null)
        );
        assertThat(branches).extracting(GroupedPlacementRow::groupKey).containsExactly("CSE", "IT");
        assertThat(analyticsQueryRepository.fetchFilteredCompanyPage(
                new AnalyticsFilter(null, null, null, acmeCancelled.getId(), null, null),
                PageRequest.of(0, 10)
        ).getContent()).hasSize(1);

        // Branch-scoped student dashboard drive queries exclude empty-branch, unverified, disabled, and cross-branch drives
        Company disabledVerified = createCompany("dis@gamma.com", "Gamma Disabled", CompanyVerificationStatus.VERIFIED);
        disabledVerified.getUser().setEnabled(false);
        userRepository.saveAndFlush(disabledVerified.getUser());
        Company unverifiedCo = createCompany("unv@delta.com", "Delta Pending", CompanyVerificationStatus.PENDING);

        PlacementDrive cseOnly = createDrive(acme, "CSE Core", DriveStatus.OPEN, now.minusDays(1), now.plusDays(4));
        cseOnly.getEligibleBranches().add("CSE");
        driveRepository.saveAndFlush(cseOnly);

        PlacementDrive csaiOnly = createDrive(beta, "CSAI Core", DriveStatus.OPEN, now.minusDays(1), now.plusDays(4));
        csaiOnly.getEligibleBranches().add("CSAI");
        driveRepository.saveAndFlush(csaiOnly);

        PlacementDrive disabledCse = createDrive(disabledVerified, "Disabled CSE", DriveStatus.OPEN, now.minusDays(1), now.plusDays(4));
        disabledCse.getEligibleBranches().add("CSE");
        driveRepository.saveAndFlush(disabledCse);

        PlacementDrive unverifiedCse = createDrive(unverifiedCo, "Unverified CSE", DriveStatus.OPEN, now.minusDays(1), now.plusDays(4));
        unverifiedCse.getEligibleBranches().add("CSE");
        driveRepository.saveAndFlush(unverifiedCse);

        assertThat(dashboardQueryRepository.countCurrentlyOpenDrivesForBranch("CSE", now)).isEqualTo(1L);
        assertThat(dashboardQueryRepository.countCurrentlyOpenDrivesForBranch("CSAI", now)).isEqualTo(1L);
        assertThat(dashboardQueryRepository.countCurrentlyOpenDrivesForBranch("IT", now)).isZero();
        assertThat(dashboardQueryRepository.findCandidateOpenDrivesForEligibility(s2, "CSE", now))
                .extracting(PlacementDrive::getJobTitle)
                .containsExactly("CSE Core");
    }

    @Test
    void phase7cQueries_alignOfferDatesDeduplicateMonthlyPlacementsScopePlacementAndPreserveBranchParity() {
        LocalDateTime aug = LocalDateTime.of(2026, 8, 10, 10, 0);
        LocalDateTime nov = LocalDateTime.of(2026, 11, 20, 10, 0);
        LocalDateTime dec = LocalDateTime.of(2026, 12, 10, 10, 0);
        LocalDateTime now = LocalDateTime.of(2026, 12, 20, 12, 0);

        Student csePlaced = createStudent("cse.placed@jecrc.ac.in", "CSE Placed", "23CS101", "CSE", 2027,
                VerificationStatus.VERIFIED, PlacementStatus.PLACED);
        Student csaiUnplaced = createStudent("csai.unplaced@jecrc.ac.in", "CSAI Unplaced", "23CAI101", "CSAI", 2027,
                VerificationStatus.VERIFIED, PlacementStatus.UNPLACED);

        // Students registered in August (not December) to verify placement activity date filtering
        jdbcTemplate.update("update students set created_at = ? where id in (?, ?)",
                Timestamp.valueOf(aug), csePlaced.getId(), csaiUnplaced.getId());

        Company alpha = createCompany("hr@alpha-pt.com", "Alpha Systems", CompanyVerificationStatus.VERIFIED);
        Company beta = createCompany("hr@beta-pt.com", "Beta Labs", CompanyVerificationStatus.VERIFIED);
        Company gamma = createCompany("hr@gamma-pt.com", "Gamma Cloud", CompanyVerificationStatus.VERIFIED);
        jdbcTemplate.update("update companies set created_at = ? where id in (?, ?, ?)",
                Timestamp.valueOf(nov), alpha.getId(), beta.getId(), gamma.getId());

        PlacementDrive alphaDrive = createDrive(alpha, "Alpha CSE Role", DriveStatus.OPEN, nov.minusDays(2), now.plusDays(5));
        alphaDrive.getEligibleBranches().add("CSE");
        driveRepository.saveAndFlush(alphaDrive);

        PlacementDrive betaDrive = createDrive(beta, "Beta CSAI & CSE", DriveStatus.OPEN, nov.minusDays(2), now.plusDays(5));
        betaDrive.getEligibleBranches().addAll(Set.of("CSE", "CSAI"));
        driveRepository.saveAndFlush(betaDrive);

        // Application submitted in November, offer released in November, ACCEPTED in December
        Application novAppAlpha = createApp(csePlaced, alphaDrive, ApplicationStatus.SELECTED);
        jdbcTemplate.update("update applications set applied_at = ? where id = ?",
                Timestamp.valueOf(nov), novAppAlpha.getId());
        createOffer(novAppAlpha, OfferStatus.ACCEPTED, new BigDecimal("16.00"), nov, now.plusDays(5), dec);

        // Same student ALSO applied & accepted another offer earlier in November -> must not double-count studentsPlaced across Nov & Dec
        Application novAppBeta = createApp(csePlaced, betaDrive, ApplicationStatus.SELECTED);
        jdbcTemplate.update("update applications set applied_at = ? where id = ?",
                Timestamp.valueOf(nov), novAppBeta.getId());
        createOffer(novAppBeta, OfferStatus.ACCEPTED, new BigDecimal("12.00"), nov, now.plusDays(5), nov.plusDays(1));

        // CSAI student applied in Dec to Beta & rejected at Beta; draft + withdrawn + overdue/no-show interviews
        Application decAppBeta = createApp(csaiUnplaced, betaDrive, ApplicationStatus.REJECTED);
        jdbcTemplate.update("update applications set applied_at = ? where id = ?",
                Timestamp.valueOf(dec), decAppBeta.getId());
        createOffer(decAppBeta, OfferStatus.DRAFT, new BigDecimal("10.00"), null, now.plusDays(5), null);

        createInterview(decAppBeta, 1, InterviewStatus.SCHEDULED, now.minusHours(2)); // overdue
        createInterview(decAppBeta, 2, InterviewStatus.NO_SHOW, now.minusDays(1)); // no-show

        // Dec filter: Alpha has 0 Dec applications and 1 Dec offer acceptance (from Nov app)
        AnalyticsFilter decFilter = new AnalyticsFilter(
                null, null, null, null,
                LocalDateTime.of(2026, 12, 1, 0, 0),
                LocalDateTime.of(2026, 12, 31, 23, 59)
        );
        var decCompanyApps = analyticsQueryRepository.fetchCompanyApplicationMetrics(
                List.of(alpha.getId(), beta.getId()), decFilter);
        var decCompanyOffers = analyticsQueryRepository.fetchCompanyOfferMetrics(
                List.of(alpha.getId(), beta.getId()), decFilter);

        assertThat(decCompanyApps.get(alpha.getId())).isNull();
        assertThat(decCompanyOffers.get(alpha.getId()).offersIssued()).isZero();
        assertThat(decCompanyOffers.get(alpha.getId()).offersAccepted()).isEqualTo(1L);
        assertThat(decCompanyApps.get(beta.getId()).applicationsReceived()).isEqualTo(1L);
        assertThat(decCompanyApps.get(beta.getId()).cohortAcceptedOffers()).isZero();

        // /analytics/placement filters by companyId, driveId, and placement-activity date (not Aug created_at)
        var alphaPlacement = analyticsQueryRepository.fetchStudentPlacementTotals(
                new AnalyticsFilter(null, null, alpha.getId(), null, null, null));
        assertThat(alphaPlacement.totalRegistered()).isEqualTo(1L);
        assertThat(alphaPlacement.placed()).isEqualTo(1L);

        var decActivityPlacement = analyticsQueryRepository.fetchStudentPlacementTotals(decFilter);
        assertThat(decActivityPlacement.totalRegistered()).isEqualTo(2L);
        assertThat(decActivityPlacement.placed()).isEqualTo(1L);

        // Monthly trends count csePlaced once in earliest month (Nov=1, Dec=0) while offersAccepted counts in both (Nov=1, Dec=1)
        var monthlyAccepted = analyticsQueryRepository.fetchMonthlyOffersAcceptedAndStudentsPlaced(
                new AnalyticsFilter(null, null, null, null, null, null));
        assertThat(monthlyAccepted).hasSize(2);
        assertThat(monthlyAccepted.get(0).month()).isEqualTo(11);
        assertThat(monthlyAccepted.get(0).primaryCount()).isEqualTo(1L);
        assertThat(monthlyAccepted.get(0).secondaryCount()).isEqualTo(1L);
        assertThat(monthlyAccepted.get(1).month()).isEqualTo(12);
        assertThat(monthlyAccepted.get(1).primaryCount()).isEqualTo(1L);
        assertThat(monthlyAccepted.get(1).secondaryCount()).isZero();

        // Deterministic company pagination tie-breaker when createdAt is identical across all 3 companies
        var p0 = analyticsQueryRepository.fetchFilteredCompanyPage(
                new AnalyticsFilter(null, null, null, null, null, null),
                PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "createdAt")));
        var p1 = analyticsQueryRepository.fetchFilteredCompanyPage(
                new AnalyticsFilter(null, null, null, null, null, null),
                PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "createdAt")));
        assertThat(p0.getContent()).extracting(AnalyticsQueryRepository.CompanyHeaderRow::companyId)
                .containsExactly(alpha.getId(), beta.getId());
        assertThat(p1.getContent()).extracting(AnalyticsQueryRepository.CompanyHeaderRow::companyId)
                .containsExactly(gamma.getId());

        // Branch Admin queries keep CSE and CSAI completely separate and exclude DRAFT from Company Offers Issued
        var cseBranchStats = dashboardQueryRepository.fetchBranchStudentStatisticsWithEligible("CSE");
        var csaiBranchStats = dashboardQueryRepository.fetchBranchStudentStatisticsWithEligible("CSAI");
        assertThat(cseBranchStats.studentStatistics().getTotalRegisteredStudents()).isEqualTo(1L);
        assertThat(cseBranchStats.studentStatistics().getPlacedStudents()).isEqualTo(1L);
        assertThat(csaiBranchStats.studentStatistics().getTotalRegisteredStudents()).isEqualTo(1L);
        assertThat(csaiBranchStats.studentStatistics().getPlacedStudents()).isZero();

        assertThat(dashboardQueryRepository.fetchBranchDriveStatistics("CSE", now).getTotalAccessibleDrives()).isEqualTo(2L);
        assertThat(dashboardQueryRepository.fetchBranchDriveStatistics("CSAI", now).getTotalAccessibleDrives()).isEqualTo(1L);

        var betaOffers = dashboardQueryRepository.fetchCompanyOfferStats(beta.getId(), now);
        assertThat(betaOffers.getTotalOffers()).isEqualTo(2L);
        assertThat(betaOffers.getTotalOffersIssued()).isEqualTo(1L);
        assertThat(betaOffers.getAccepted()).isEqualTo(1L);
        assertThat(betaOffers.getDraft()).isEqualTo(1L);

        var csaiInterviews = dashboardQueryRepository.fetchStudentInterviewStats(csaiUnplaced.getId(), now);
        assertThat(csaiInterviews.getTotalInterviews()).isEqualTo(2L);
        assertThat(csaiInterviews.getOverdueInterviews()).isEqualTo(1L);
        assertThat(csaiInterviews.getNoShowInterviews()).isEqualTo(1L);
    }

    private Student createStudent(
            String email,
            String name,
            String enrollment,
            String branch,
            int gradYear,
            VerificationStatus verification,
            PlacementStatus placement
    ) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword("hashed");
        u.setRole(UserRole.STUDENT);
        u.setEnabled(true);
        userRepository.saveAndFlush(u);

        Student s = new Student();
        s.setUser(u);
        s.setCollegeName("JECRC");
        s.setCourse("B.Tech");
        s.setBranch(branch);
        s.setEnrollmentNumber(enrollment);
        s.setCurrentSemester(7);
        s.setGraduationYear(gradYear);
        s.setCgpa(new BigDecimal("8.50"));
        s.setActiveBacklogs(0);
        s.setTotalBacklogs(0);
        s.setVerificationStatus(verification);
        s.setPlacementStatus(placement);
        return studentRepository.saveAndFlush(s);
    }

    private Company createCompany(String email, String name, CompanyVerificationStatus status) {
        User u = new User();
        u.setFullName(name + " HR");
        u.setEmail(email);
        u.setPassword("hashed");
        u.setRole(UserRole.COMPANY);
        u.setEnabled(true);
        userRepository.saveAndFlush(u);

        Company c = new Company();
        c.setUser(u);
        c.setCompanyName(name);
        c.setIndustry("Software");
        c.setLocation("Bengaluru");
        c.setCompanySize(CompanySize.MEDIUM_201_1000);
        c.setContactEmail(email);
        RecruiterInfo ri = new RecruiterInfo();
        ri.setName("Recruiter");
        ri.setEmail(email);
        c.setRecruiterInfo(ri);
        c.setVerificationStatus(status);
        return companyRepository.saveAndFlush(c);
    }

    private PlacementDrive createDrive(
            Company company,
            String title,
            DriveStatus status,
            LocalDateTime opening,
            LocalDateTime closing
    ) {
        PlacementDrive d = new PlacementDrive();
        d.setCompany(company);
        d.setJobTitle(title);
        d.setJobDescription("Engineering role");
        d.setJobLocation("Bengaluru");
        d.setWorkMode(WorkMode.HYBRID);
        d.setEmploymentType(EmploymentType.FULL_TIME);
        d.setCtcLpa(new BigDecimal("18.00"));
        d.setMinCgpa(new BigDecimal("7.00"));
        d.setMaxActiveBacklogs(0);
        d.setVacancies(5);
        d.setApplicationOpeningDate(opening);
        d.setApplicationClosingDate(closing);
        d.setStatus(status);
        return driveRepository.saveAndFlush(d);
    }

    private Application createApp(Student student, PlacementDrive drive, ApplicationStatus status) {
        Application a = new Application();
        a.setStudent(student);
        a.setDrive(drive);
        a.setStatus(status);
        return applicationRepository.saveAndFlush(a);
    }

    private Interview createInterview(
            Application app,
            int roundNumber,
            InterviewStatus status,
            LocalDateTime scheduledAt
    ) {
        Interview i = new Interview();
        i.setApplication(app);
        i.setRoundName("Round " + roundNumber);
        i.setRoundNumber(roundNumber);
        i.setInterviewType(InterviewType.TECHNICAL);
        i.setInterviewMode(InterviewMode.ONLINE);
        i.setScheduledAt(scheduledAt);
        i.setDurationMinutes(60);
        i.setMeetingLink("https://meet.example.com/" + roundNumber);
        i.setInterviewerName("Interviewer");
        i.setInterviewerEmail("int@corp.com");
        i.setStatus(status);
        i.setInternalRemarks("CONFIDENTIAL_NOTE");
        return interviewRepository.saveAndFlush(i);
    }

    private Offer createOffer(
            Application app,
            OfferStatus status,
            BigDecimal ctcLpa,
            LocalDateTime releaseDate,
            LocalDateTime expiryDate,
            LocalDateTime respondedAt
    ) {
        Offer o = new Offer();
        o.setApplication(app);
        o.setJobTitle(app.getDrive().getJobTitle());
        o.setEmploymentType(EmploymentType.FULL_TIME);
        o.setWorkLocation("Bengaluru");
        o.setCtcLpa(ctcLpa);
        o.setOfferReleaseDate(releaseDate);
        o.setOfferExpiryDate(expiryDate);
        o.setExpectedJoiningDate(LocalDate.of(2027, 7, 1));
        o.setStatus(status);
        o.setRespondedAt(respondedAt);
        return offerRepository.saveAndFlush(o);
    }
}
