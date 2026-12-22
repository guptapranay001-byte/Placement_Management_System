package com.placement.config;

import com.placement.application.dto.ApplicationSummaryResponse;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.application.service.ApplicationService;
import com.placement.attendance.dto.AttendanceResponse;
import com.placement.attendance.dto.StudentAttendanceResponse;
import com.placement.attendance.entity.Attendance;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.attendance.service.AttendanceService;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.common.response.PagedResponse;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.dashboard.dto.AdminDashboardResponse;
import com.placement.dashboard.dto.AnalyticsFilter;
import com.placement.dashboard.dto.CompanyDashboardResponse;
import com.placement.dashboard.dto.PackageAnalyticsResponse;
import com.placement.dashboard.dto.PlacementAnalyticsResponse;
import com.placement.dashboard.dto.StudentDashboardResponse;
import com.placement.dashboard.repository.AnalyticsQueryRepository;
import com.placement.dashboard.service.AnalyticsService;
import com.placement.dashboard.service.DashboardService;
import com.placement.interview.dto.InterviewSummaryResponse;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewFeedback;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewRecommendation;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.interview.service.InterviewService;
import com.placement.notification.event.PlacementNotificationEvent;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.notification.service.NotificationService;
import com.placement.offer.dto.OfferSummaryResponse;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.offer.service.OfferService;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.dto.StudentSummaryResponse;
import com.placement.student.entity.AcademicRecord;
import com.placement.student.entity.Gender;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.StudentCertification;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import com.placement.student.service.StudentService;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceUnit;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class Pt021QueryOptimizationIntegrationTest {

    @PersistenceUnit
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private DataSource dataSource;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private DashboardService dashboardService;
    @Autowired
    private AnalyticsService analyticsService;
    @Autowired
    private AnalyticsQueryRepository analyticsQueryRepository;
    @Autowired
    private StudentService studentService;
    @Autowired
    private ApplicationService applicationService;
    @Autowired
    private InterviewService interviewService;
    @Autowired
    private OfferService offerService;
    @Autowired
    private AttendanceService attendanceService;
    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AttendanceRepository attendanceRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private NotificationAnnouncementRepository announcementRepository;
    @Autowired
    private OfferRepository offerRepository;
    @Autowired
    private InterviewRepository interviewRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private ResumeRepository resumeRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private EmailVerificationOtpRepository otpRepository;
    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    @AfterEach
    void cleanDb() {
        attendanceRepository.deleteAllInBatch();
        notificationRepository.deleteAllInBatch();
        announcementRepository.deleteAllInBatch();
        offerRepository.deleteAllInBatch();
        interviewRepository.deleteAllInBatch();
        applicationRepository.deleteAllInBatch();
        resumeRepository.deleteAllInBatch();
        driveRepository.deleteAll();
        companyRepository.deleteAllInBatch();
        studentRepository.deleteAll();
        refreshTokenRepository.deleteAllInBatch();
        otpRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void pt021SchemaMetadata_includesApprovedStudentGradYearAndOfferStatusRespondedAtIndexes() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();

            Set<String> studentIndexes = new HashSet<>();
            try (ResultSet rs = metaData.getIndexInfo(null, null, "students", false, false)) {
                while (rs.next()) {
                    String name = rs.getString("INDEX_NAME");
                    if (name != null) {
                        studentIndexes.add(name.toLowerCase(Locale.ROOT));
                    }
                }
            }
            assertThat(studentIndexes).contains("idx_students_graduation_year");

            Set<String> offerIndexes = new HashSet<>();
            try (ResultSet rs = metaData.getIndexInfo(null, null, "offers", false, false)) {
                while (rs.next()) {
                    String name = rs.getString("INDEX_NAME");
                    if (name != null) {
                        offerIndexes.add(name.toLowerCase(Locale.ROOT));
                    }
                }
            }
            assertThat(offerIndexes).contains("idx_offers_status_responded_at");
        }
    }

    @Test
    void studentDashboard_pushesGradYearToSqlAndAvoidsDriveEntityHydration() {
        Student student = createStudent(
                "Opt Student", "opt.cse27@jecrc.ac.in", "23OPT001", DepartmentBranch.CSE, 2027,
                PlacementStatus.UNPLACED, Set.of("Java", "Spring Boot")
        );
        Company company = createVerifiedCompany("ScaleTech", "hr@scaletech.io");

        // 1. Matches graduation year 2027 + skills
        createDrive(company, "Java Match 2027", DriveStatus.OPEN, Set.of("CSE"), Set.of(2027), Set.of("Java"));
        // 2. Empty graduation years -> eligible + empty skills
        createDrive(company, "All Years Open", DriveStatus.OPEN, Set.of("CSE"), Set.of(), Set.of());
        // 3. Wrong graduation year (excluded in SQL before skills query runs)
        createDrive(company, "Batch 2026 Only", DriveStatus.OPEN, Set.of("CSE"), Set.of(2026), Set.of("Java"));
        // 4. Matching year, missing required skill
        createDrive(company, "Rust 2027 Only", DriveStatus.OPEN, Set.of("CSE"), Set.of(2027), Set.of("Rust"));
        // 5. Cross-branch CSAI
        createDrive(company, "CSAI 2027 Only", DriveStatus.OPEN, Set.of("CSAI"), Set.of(2027), Set.of("Java"));

        Statistics stats = enableAndClearStats();
        StudentDashboardResponse response = dashboardService.getStudentDashboard(student.getUser().getId());

        assertThat(response.getPlacementDrives().getTotalCurrentlyOpenDrives()).isEqualTo(4L);
        assertThat(response.getPlacementDrives().getTotalEligibleDrives()).isEqualTo(2L);
        assertThat(stats.getEntityStatistics(PlacementDrive.class.getName()).getLoadCount()).isZero();
        assertThat(stats.getEntityStatistics(PlacementDrive.class.getName()).getFetchCount()).isZero();
        // Student load + skills collection + open count + candidate IDs + required skills + 3 stat queries + 4 preview queries
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(14L);
    }

    @Test
    void studentElementCollections_batchLoadWithBatchSize25AcrossStudents() {
        Offer firstOffer = null;
        for (int i = 0; i < 6; i++) {
            createStudent(
                    "Batch " + i, "b" + i + ".it27@jecrc.ac.in", "23BAT00" + i,
                    DepartmentBranch.IT, 2027, PlacementStatus.UNPLACED, Set.of("Java", "SQL")
            );
        }

        Statistics stats = enableAndClearStats();
        transactionTemplate.executeWithoutResult(status -> {
            List<Student> loaded = studentRepository.findAll();
            assertThat(loaded).hasSize(6);
            for (Student s : loaded) {
                assertThat(s.getSkills()).isNotEmpty();
                assertThat(s.getCertifications()).hasSize(1);
            }
        });

        // 1 student query + batched skills (<=2) + batched certifications (<=2) + batched users/records
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(12L);
    }

    @Test
    void adminDashboardCompanyDashboardAndAnalytics_eliminateDuplicateQueriesAndPreserveResults() {
        Student s1 = createStudent(
                "Placed CSE", "p.cse27@jecrc.ac.in", "23AN001",
                DepartmentBranch.CSE, 2027, PlacementStatus.PLACED, Set.of("Java")
        );
        Student s2 = createStudent(
                "Unplaced CSAI", "u.csai27@jecrc.ac.in", "23AN002",
                DepartmentBranch.CSAI, 2027, PlacementStatus.UNPLACED, Set.of("Python")
        );
        Company company = createVerifiedCompany("Vector Labs", "hr@vector.io");
        PlacementDrive drive = createDrive(
                company, "Backend Engineer", DriveStatus.OPEN, Set.of("CSE", "CSAI"), Set.of(2027), Set.of()
        );

        Application a1 = createApplication(s1, drive, ApplicationStatus.SELECTED);
        Application a2 = createApplication(s2, drive, ApplicationStatus.SHORTLISTED);
        createOffer(a1, OfferStatus.ACCEPTED, new BigDecimal("18.00"), LocalDateTime.now().plusDays(10));
        createOffer(a2, OfferStatus.PENDING, new BigDecimal("14.00"), LocalDateTime.now().plusDays(10));

        // 1. Admin Dashboard reuses eligibleStudents in fetchAdminStudentStatisticsWithEligible (no duplicate student scan)
        Statistics stats = enableAndClearStats();
        AdminDashboardResponse adminDash = dashboardService.getAdminDashboard();
        assertThat(adminDash.getStudentStatistics().getTotalRegisteredStudents()).isEqualTo(2L);
        assertThat(adminDash.getPlacementStatistics().getTotalEligibleStudents()).isEqualTo(2L);
        assertThat(adminDash.getPlacementStatistics().getTotalPlacedStudents()).isEqualTo(1L);
        assertThat(adminDash.getPlacementStatistics().getPlacementPercentage()).isEqualByComparingTo("50.00");
        assertThat(stats.getPrepareStatementCount()).isEqualTo(7L);

        // 2. Placement Analytics derives totals from branchWisePlacement (scope check + 2 queries)
        User analyticsAdmin = createUser("Analytics Admin", "analytics.pt021@jecrc.ac.in", UserRole.SUPER_ADMIN, null);
        AnalyticsFilter emptyFilter = new AnalyticsFilter(null, null, null, null, null, null);
        var expectedTotals = analyticsQueryRepository.fetchStudentPlacementTotals(emptyFilter);
        stats = enableAndClearStats();
        PlacementAnalyticsResponse placementAnalytics = analyticsService.getPlacementAnalytics(analyticsAdmin.getId(), emptyFilter);
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3L);
        assertThat(placementAnalytics.getTotalRegisteredStudents()).isEqualTo(expectedTotals.totalRegistered());
        assertThat(placementAnalytics.getTotalEligibleStudents()).isEqualTo(expectedTotals.totalEligible());
        assertThat(placementAnalytics.getPlacedStudents()).isEqualTo(expectedTotals.placed());
        assertThat(placementAnalytics.getUnplacedStudents()).isEqualTo(expectedTotals.unplaced());
        assertThat(placementAnalytics.getOptedOutStudents()).isEqualTo(expectedTotals.optedOut());

        // 3. Package Analytics combines max-package + accepted-offer count into 1 Offer scan (+ scope check)
        stats = enableAndClearStats();
        PackageAnalyticsResponse packageAnalytics = analyticsService.getPackageAnalytics(analyticsAdmin.getId(), emptyFilter);
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(2L);
        assertThat(packageAnalytics.getPlacedStudentsWithPackageCount()).isEqualTo(1L);
        assertThat(packageAnalytics.getAcceptedOffersCount()).isEqualTo(1L);
        assertThat(packageAnalytics.getAverageCtcLpa()).isEqualByComparingTo("18.00");

        // 4. Conditional joins allow unfiltered trends, applications, and company analytics to stay parity-identical
        assertThat(analyticsService.getApplicationAnalytics(analyticsAdmin.getId(), emptyFilter).getTotalApplications()).isEqualTo(2L);
        assertThat(analyticsService.getRecruitmentTrends(analyticsAdmin.getId(), emptyFilter).getMonthlyTrends()).isNotEmpty();
        assertThat(analyticsService.getCompanyAnalytics(analyticsAdmin.getId(), emptyFilter, PageRequest.of(0, 10)).getContent().getFirst().getOffersAccepted())
                .isEqualTo(1L);

        // 5. Company Dashboard returns verificationRemarks + recruiterDesignation + recruiterPhone in single lookup
        CompanyDashboardResponse companyDash = dashboardService.getCompanyDashboard(company.getUser().getId());
        assertThat(companyDash.getCompanyInfo().getVerificationRemarks()).isEqualTo("Verified partner");
        assertThat(companyDash.getCompanyInfo().getRecruiterDesignation()).isEqualTo("Talent Acquisition Lead");
        assertThat(companyDash.getCompanyInfo().getRecruiterPhone()).isEqualTo("+91 9811122233");
    }

    @Test
    void dtoSummaryProjections_eliminateAcademicRecordNPlusOneAndNotificationBatchingReducesQueries() {
        User superAdmin = createUser("Super Admin", "super.pt021@jecrc.ac.in", UserRole.SUPER_ADMIN, null);
        User secondAdmin = createUser("Super Admin 2", "super2.pt021@jecrc.ac.in", UserRole.SUPER_ADMIN, null);
        Company company = createVerifiedCompany("Nimbus Corp", "hr@nimbus.io");
        PlacementDrive drive = createDrive(
                company, "Cloud Engineer", DriveStatus.OPEN, Set.of("CSE", "IT"), Set.of(2027), Set.of()
        );

        Student firstStudent = null;
        Offer firstOffer = null;
        for (int i = 0; i < 6; i++) {
            DepartmentBranch branch = i % 2 == 0 ? DepartmentBranch.CSE : DepartmentBranch.IT;
            Student s = createStudent(
                    "Proj Student " + i,
                    "proj" + i + "." + branch.getCode().toLowerCase(Locale.ROOT) + "27@jecrc.ac.in",
                    "23PRJ00" + i,
                    branch,
                    2027,
                    PlacementStatus.UNPLACED,
                    Set.of("Java")
            );
            if (firstStudent == null) {
                firstStudent = s;
            }
            Application app = createApplication(s, drive, ApplicationStatus.SHORTLISTED);

            Interview interview = new Interview();
            interview.setApplication(app);
            interview.setRoundName("Technical " + i);
            interview.setRoundNumber(1);
            interview.setInterviewType(InterviewType.TECHNICAL);
            interview.setInterviewMode(InterviewMode.ONLINE);
            interview.setScheduledAt(LocalDateTime.now().plusDays(1 + i));
            interview.setDurationMinutes(45);
            interview.setMeetingLink("https://meet.example.com/" + i);
            interview.setInterviewerName("Panel " + i);
            interview.setInterviewerEmail("panel" + i + "@nimbus.io");
            interview.setStatus(InterviewStatus.SCHEDULED);
            if (i % 2 == 0) {
                InterviewFeedback fb = new InterviewFeedback();
                fb.setTechnicalRating(8);
                fb.setOverallScore(new BigDecimal("85.00"));
                fb.setStrengths("Strong core CS");
                fb.setRecommendation(InterviewRecommendation.HIRE);
                fb.setSubmittedAt(LocalDateTime.now());
                fb.setSubmittedByUserId(superAdmin.getId());
                interview.setFeedback(fb);
            }
            interviewRepository.saveAndFlush(interview);

            Offer savedOffer = createOffer(
                    app,
                    i == 0 ? OfferStatus.PENDING : OfferStatus.ACCEPTED,
                    new BigDecimal("15.00"),
                    i == 0 ? LocalDateTime.now().minusMinutes(5) : LocalDateTime.now().plusDays(5)
            );
            if (i == 0) {
                Long savedOfferId = savedOffer.getId();
                firstOffer = transactionTemplate.execute(st -> {
                    Offer loaded = offerRepository.findDetailedById(savedOfferId).orElseThrow();
                    loaded.getApplication().getStudent().getUser().getEmail();
                    loaded.getApplication().getDrive().getCompany().getUser().getEmail();
                    return loaded;
                });
            }

            Attendance attendance = new Attendance();
            attendance.setApplication(app);
            attendance.setAttendanceStatus(i % 2 == 0 ? AttendanceStatus.PRESENT : AttendanceStatus.ABSENT);
            attendance.setRemarks("Checked in");
            attendance.setMarkedBy(superAdmin);
            attendanceRepository.saveAndFlush(attendance);
        }

        // Student summary projection: admin scope check + 1 Tuple SELECT (page 0 has 6 < 20, count skipped) -> zero AcademicRecord N+1
        Statistics stats = enableAndClearStats();
        PagedResponse<StudentSummaryResponse> studentsPage = studentService.listStudents(
                superAdmin.getId(), null, 2027, null, null, null, null, "Proj",
                PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "user.fullName"))
        );
        assertThat(studentsPage.getTotalElements()).isEqualTo(6L);
        assertThat(stats.getEntityStatistics(AcademicRecord.class.getName()).getLoadCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3L);

        // Application summary projection (+ admin scope check)
        stats = enableAndClearStats();
        PagedResponse<ApplicationSummaryResponse> appsPage = applicationService.listApplicationsForAdmin(
                superAdmin.getId(), drive.getId(), null, null, null, null, null, null, null, "Proj",
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "appliedAt"))
        );
        assertThat(appsPage.getTotalElements()).isEqualTo(6L);
        assertThat(stats.getEntityStatistics(AcademicRecord.class.getName()).getLoadCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3L);

        // Interview summary projection (handles both null and populated embedded InterviewFeedback)
        stats = enableAndClearStats();
        PagedResponse<InterviewSummaryResponse> interviewsPage = interviewService.listInterviewsForAdmin(
                superAdmin.getId(), null, null, drive.getId(), null, null, null, null, null, null, "Proj", null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "scheduledAt"))
        );
        assertThat(interviewsPage.getTotalElements()).isEqualTo(6L);
        assertThat(interviewsPage.getContent()).anyMatch(InterviewSummaryResponse::isFeedbackSubmitted);
        assertThat(interviewsPage.getContent()).anyMatch(row -> !row.isFeedbackSubmitted() && row.getInterviewScore() == null);
        assertThat(stats.getEntityStatistics(AcademicRecord.class.getName()).getLoadCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3L);

        // Offer summary projection (preserves on-read PENDING -> EXPIRED transition)
        stats = enableAndClearStats();
        PagedResponse<OfferSummaryResponse> offersPage = offerService.listOffersForAdmin(
                superAdmin.getId(), null, null, drive.getId(), null, null, null, null, null, null, null, null, "Proj", null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "offerReleaseDate"))
        );
        assertThat(offersPage.getTotalElements()).isEqualTo(6L);
        assertThat(offersPage.getContent()).anyMatch(o -> o.getStatus() == OfferStatus.EXPIRED);
        assertThat(stats.getEntityStatistics(AcademicRecord.class.getName()).getLoadCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3L);

        // Attendance admin + student projections
        stats = enableAndClearStats();
        PagedResponse<AttendanceResponse> adminAttendance = attendanceService.listAttendanceForAdmin(
                superAdmin.getId(), drive.getId(), null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        assertThat(adminAttendance.getTotalElements()).isEqualTo(6L);
        assertThat(stats.getEntityStatistics(AcademicRecord.class.getName()).getLoadCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3L);

        stats = enableAndClearStats();
        PagedResponse<StudentAttendanceResponse> myAttendance = attendanceService.listMyAttendance(
                firstStudent.getUser().getId(), null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        assertThat(myAttendance.getTotalElements()).isEqualTo(1L);
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3L);

        // NotificationService.recordEventNotifications batching across student + company + 2 super admins
        PlacementNotificationEvent batchedEvent = PlacementNotificationEvent.offerReleased(firstOffer);

        stats = enableAndClearStats();
        var delivered = notificationService.recordEventNotifications(batchedEvent);
        assertThat(delivered).hasSize(4); // firstStudent + company + superAdmin + secondAdmin
        // Constant 3 SELECT/JPQL queries (1 batch users IN + 1 super_admin role IN + 1 batch existing keys IN)
        // plus 4 IDENTITY inserts (1 per delivered notification row) = 7 prepared statements total.
        assertThat(stats.getQueryExecutionCount()).isLessThanOrEqualTo(3L);
        assertThat(stats.getPrepareStatementCount()).isEqualTo(7L);

        // Re-running is idempotent and sends 0 duplicates using only those 3 batched SELECT checks
        stats = enableAndClearStats();
        assertThat(notificationService.recordEventNotifications(batchedEvent)).isEmpty();
        assertThat(stats.getPrepareStatementCount()).isEqualTo(3L);
        assertThat(secondAdmin.getId()).isNotNull();
    }

    private Statistics enableAndClearStats() {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();
        return stats;
    }

    private User createUser(String name, String email, UserRole role, DepartmentBranch branch) {
        User user = new User();
        user.setFullName(name);
        user.setEmail(email);
        user.setPassword("encoded-password");
        user.setRole(role);
        user.setInstitution(branch != null ? Institution.JECRC_FOUNDATION : null);
        user.setBranch(branch);
        user.setEnabled(true);
        user.setEmailVerified(true);
        return userRepository.saveAndFlush(user);
    }

    private Student createStudent(
            String name,
            String email,
            String enrollment,
            DepartmentBranch branch,
            int gradYear,
            PlacementStatus placementStatus,
            Set<String> skills
    ) {
        User user = createUser(name, email, UserRole.STUDENT, branch);
        Student s = new Student();
        s.setUser(user);
        s.setCollegeName("JECRC Foundation");
        s.setCourse("B.Tech");
        s.setBranch(branch.getCode());
        s.setEnrollmentNumber(enrollment);
        s.setCurrentSemester(7);
        s.setGraduationYear(gradYear);
        s.setCgpa(new BigDecimal("8.80"));
        s.setActiveBacklogs(0);
        s.setTotalBacklogs(0);
        s.setGender(Gender.MALE);
        s.setSkills(new HashSet<>(skills));
        s.setCertifications(List.of(new StudentCertification(
                "AWS Cloud Practitioner", "AWS", LocalDate.of(2025, 1, 10), null, "CERT-1", null
        )));
        s.setVerificationStatus(VerificationStatus.VERIFIED);
        s.setPlacementStatus(placementStatus);
        s.setProfileCompletionPercentage(85);

        AcademicRecord record = new AcademicRecord();
        record.setTenthBoard("CBSE");
        record.setTenthPassingYear(2021);
        record.setTenthPercentage(new BigDecimal("92.00"));
        s.attachAcademicRecord(record);

        return studentRepository.saveAndFlush(s);
    }

    private Company createVerifiedCompany(String name, String email) {
        User user = createUser(name + " Lead", email, UserRole.COMPANY, null);
        Company company = new Company();
        company.setUser(user);
        company.setCompanyName(name);
        company.setIndustry("Software");
        company.setLocation("Jaipur");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail(email);
        company.setRecruiterInfo(new RecruiterInfo(
                "Recruiter Lead", "Talent Acquisition Lead", email, "+91 9811122233", null
        ));
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        company.setVerificationRemarks("Verified partner");
        return companyRepository.saveAndFlush(company);
    }

    private PlacementDrive createDrive(
            Company company,
            String title,
            DriveStatus status,
            Set<String> branches,
            Set<Integer> gradYears,
            Set<String> requiredSkills
    ) {
        PlacementDrive d = new PlacementDrive();
        d.setCompany(company);
        d.setJobTitle(title);
        d.setJobDescription("Large job description block for projection optimization verification.");
        d.setJobLocation("Bengaluru");
        d.setWorkMode(WorkMode.HYBRID);
        d.setEmploymentType(EmploymentType.FULL_TIME);
        d.setCtcLpa(new BigDecimal("18.00"));
        d.setMinCgpa(new BigDecimal("7.00"));
        d.setMaxActiveBacklogs(0);
        d.setEligibleBranches(branches);
        d.setEligibleGraduationYears(gradYears);
        d.setRequiredSkills(requiredSkills);
        d.setVacancies(5);
        d.setApplicationOpeningDate(LocalDateTime.now().minusDays(2));
        d.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        d.setStatus(status);
        return driveRepository.saveAndFlush(d);
    }

    private Application createApplication(Student student, PlacementDrive drive, ApplicationStatus status) {
        Application a = new Application();
        a.setStudent(student);
        a.setDrive(drive);
        a.setStatus(status);
        return applicationRepository.saveAndFlush(a);
    }

    private Offer createOffer(
            Application app,
            OfferStatus status,
            BigDecimal ctcLpa,
            LocalDateTime expiryDate
    ) {
        Offer o = new Offer();
        o.setApplication(app);
        o.setJobTitle(app.getDrive().getJobTitle());
        o.setEmploymentType(EmploymentType.FULL_TIME);
        o.setWorkLocation("Bengaluru");
        o.setCtcLpa(ctcLpa);
        o.setOfferReleaseDate(LocalDateTime.now().minusDays(1));
        o.setOfferExpiryDate(expiryDate);
        o.setExpectedJoiningDate(LocalDate.now().plusMonths(3));
        o.setStatus(status);
        if (status == OfferStatus.ACCEPTED) {
            o.setRespondedAt(LocalDateTime.now());
        }
        return offerRepository.saveAndFlush(o);
    }
}
