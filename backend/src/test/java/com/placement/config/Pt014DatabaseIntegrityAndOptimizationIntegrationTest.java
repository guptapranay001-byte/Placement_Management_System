package com.placement.config;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.application.repository.ApplicationSpecifications;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.RefreshToken;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.auth.service.RefreshTokenCleanupScheduler;
import com.placement.auth.service.RefreshTokenService;
import com.placement.common.util.TokenHashUtil;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.dashboard.dto.AnalyticsFilter;
import com.placement.dashboard.repository.AnalyticsQueryRepository;
import com.placement.dashboard.repository.DashboardQueryRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.repository.PlacementDriveSpecifications;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.entity.AcademicRecord;
import com.placement.student.entity.Gender;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.PlacementSystemApplication;
import com.placement.student.repository.StudentRepository;
import com.placement.student.repository.StudentSpecifications;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceUnit;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class Pt014DatabaseIntegrityAndOptimizationIntegrationTest {

    @Autowired
    private DataSource dataSource;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @PersistenceUnit
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RefreshTokenService refreshTokenService;
    @Autowired
    private RefreshTokenCleanupScheduler refreshTokenCleanupScheduler;
    @Autowired
    private AnalyticsQueryRepository analyticsQueryRepository;
    @Autowired
    private DashboardQueryRepository dashboardQueryRepository;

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
    void schemaMetadata_includesAllPt014IndexesAndRestrictiveAndSetNullForeignKeys() throws Exception {
        Map<String, List<String>> expectedIndexes = Map.of(
                "applications", List.of("idx_applications_resume_id", "idx_applications_drive_status", "idx_applications_student_applied_at"),
                "refresh_tokens", List.of("idx_refresh_tokens_expiry_date"),
                "placement_drives", List.of("idx_drives_status_closing"),
                "placement_drive_eligible_branches", List.of("idx_drive_branches_branch_drive"),
                "placement_drive_graduation_years", List.of("idx_drive_years_year_drive"),
                "interviews", List.of("idx_interviews_app_round_status", "idx_interviews_status_scheduled_at"),
                "users", List.of("idx_users_role_enabled_created")
        );

        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            for (var entry : expectedIndexes.entrySet()) {
                Set<String> presentIndexes = new HashSet<>();
                try (ResultSet rs = metaData.getIndexInfo(null, null, entry.getKey(), false, false)) {
                    while (rs.next()) {
                        String idxName = rs.getString("INDEX_NAME");
                        if (idxName != null) {
                            presentIndexes.add(idxName.toLowerCase(Locale.ROOT));
                        }
                    }
                }
                assertThat(presentIndexes).containsAll(entry.getValue());
            }

            // Confirm applications.resume_id uses SET NULL while students/drives use restrictive FK rules
            boolean foundResumeSetNull = false;
            boolean foundDriveRestrict = false;
            boolean foundStudentRestrict = false;
            try (ResultSet fks = metaData.getImportedKeys(null, null, "applications")) {
                while (fks.next()) {
                    String fkCol = fks.getString("FKCOLUMN_NAME").toLowerCase(Locale.ROOT);
                    short deleteRule = fks.getShort("DELETE_RULE");
                    if ("resume_id".equals(fkCol) && deleteRule == DatabaseMetaData.importedKeySetNull) {
                        foundResumeSetNull = true;
                    }
                    if ("drive_id".equals(fkCol) && (deleteRule == DatabaseMetaData.importedKeyRestrict
                            || deleteRule == DatabaseMetaData.importedKeyNoAction)) {
                        foundDriveRestrict = true;
                    }
                    if ("student_id".equals(fkCol) && (deleteRule == DatabaseMetaData.importedKeyRestrict
                            || deleteRule == DatabaseMetaData.importedKeyNoAction)) {
                        foundStudentRestrict = true;
                    }
                }
            }
            assertThat(foundResumeSetNull).isTrue();
            assertThat(foundDriveRestrict).isTrue();
            assertThat(foundStudentRestrict).isTrue();
        }
    }

    @Test
    void refreshTokenCleanupScheduler_purgesOnlyExpiredTokensAndPreservesActiveTokens() {
        User user = createUser("Refresh User", "refresh.user.it27@jecrc.ac.in", UserRole.STUDENT, DepartmentBranch.IT);

        RefreshToken expiredActive = new RefreshToken();
        expiredActive.setUser(user);
        expiredActive.setTokenHash(TokenHashUtil.sha256Hex("expired-active"));
        expiredActive.setExpiryDate(Instant.now().minusSeconds(120));
        expiredActive.setRevoked(false);
        refreshTokenRepository.saveAndFlush(expiredActive);

        RefreshToken expiredRevoked = new RefreshToken();
        expiredRevoked.setUser(user);
        expiredRevoked.setTokenHash(TokenHashUtil.sha256Hex("expired-revoked"));
        expiredRevoked.setExpiryDate(Instant.now().minusSeconds(3600));
        expiredRevoked.setRevoked(true);
        refreshTokenRepository.saveAndFlush(expiredRevoked);

        String validRaw = refreshTokenService.issueToken(user);

        refreshTokenCleanupScheduler.purgeExpiredTokens();

        List<RefreshToken> remaining = refreshTokenRepository.findAll();
        assertThat(remaining).hasSize(1);
        assertThat(remaining.getFirst().getTokenHash()).isEqualTo(TokenHashUtil.sha256Hex(validRaw));

        RefreshTokenService.RotatedToken rotated = refreshTokenService.rotateToken(validRaw);
        assertThat(rotated.refreshToken()).isNotBlank();
    }

    @Test
    void existsSubqueriesAndCanonicalBranchQueries_preventDuplicateRowsAndEnforceBranchIsolation() {
        Company company = createVerifiedCompany("Optimize Corp", "hr@optimizecorp.io");

        PlacementDrive multiBranchDrive = createDrive(
                company, "Platform Engineer", Set.of("CSE", "IT", "ECE"), Set.of(2026, 2027), DriveStatus.OPEN
        );
        PlacementDrive csaiDrive = createDrive(
                company, "ML Systems Engineer", Set.of("CSAI"), Set.of(2027), DriveStatus.OPEN
        );
        PlacementDrive wrongYearDrive = createDrive(
                company, "Legacy Grad Engineer", Set.of("CSE"), Set.of(2025), DriveStatus.OPEN
        );

        Student cseStudent = createStudentWithAcademicRecord("Aarav CSE", "aarav.cse27@jecrc.ac.in", "23CON101", DepartmentBranch.CSE, 2027);
        Student csaiStudent = createStudentWithAcademicRecord("Dia CSAI", "dia.csai27@jecrc.ac.in", "23CON102", DepartmentBranch.CSAI, 2027);

        Application cseApp = new Application();
        cseApp.setStudent(cseStudent);
        cseApp.setDrive(multiBranchDrive);
        cseApp.setStatus(ApplicationStatus.APPLIED);
        applicationRepository.saveAndFlush(cseApp);

        Application csaiApp = new Application();
        csaiApp.setStudent(csaiStudent);
        csaiApp.setDrive(csaiDrive);
        csaiApp.setStatus(ApplicationStatus.APPLIED);
        applicationRepository.saveAndFlush(csaiApp);

        // PlacementDriveSpecifications EXISTS subqueries: mixed-case "cse" + year 2027 -> only multiBranchDrive, once
        Page<PlacementDrive> openCsePage = driveRepository.findAll(
                PlacementDriveSpecifications.filterOpenForStudents(
                        LocalDateTime.now(), null, null, "cse", 2027, null
                ),
                PageRequest.of(0, 10, Sort.by("applicationClosingDate").ascending())
        );
        assertThat(openCsePage.getTotalElements()).isEqualTo(1);
        assertThat(openCsePage.getContent()).extracting(PlacementDrive::getId)
                .containsExactly(multiBranchDrive.getId());

        Page<PlacementDrive> adminCsePage = driveRepository.findAll(
                PlacementDriveSpecifications.filterForAdmin(
                        company.getId(), DriveStatus.OPEN, null, null, "cse", null, null, "Platform"
                ),
                PageRequest.of(0, 10)
        );
        assertThat(adminCsePage.getTotalElements()).isEqualTo(1);
        assertThat(adminCsePage.getContent().getFirst().getId()).isEqualTo(multiBranchDrive.getId());

        // StudentSpecifications + ApplicationSpecifications + DashboardQueryRepository + AnalyticsQueryRepository
        Page<Student> studentPage = studentRepository.findAll(
                StudentSpecifications.filterBy("cse", 2027, null, null, null, null, null),
                PageRequest.of(0, 10)
        );
        assertThat(studentPage.getTotalElements()).isEqualTo(1);
        assertThat(studentPage.getContent().getFirst().getId()).isEqualTo(cseStudent.getId());

        Page<Application> appPage = applicationRepository.findAll(
                ApplicationSpecifications.filterForAdmin(null, null, company.getId(), null, "csai", 2027, null, null, null),
                PageRequest.of(0, 10)
        );
        assertThat(appPage.getTotalElements()).isEqualTo(1);
        assertThat(appPage.getContent().getFirst().getId()).isEqualTo(csaiApp.getId());

        assertThat(dashboardQueryRepository.countCurrentlyOpenDrivesForBranch("cse", LocalDateTime.now())).isEqualTo(2L);
        assertThat(dashboardQueryRepository.countCurrentlyOpenDrivesForBranch("csai", LocalDateTime.now())).isEqualTo(1L);

        assertThat(analyticsQueryRepository.fetchStudentPlacementTotals(
                new AnalyticsFilter(null, "cse", null, null, null, null)
        ).totalRegistered()).isEqualTo(1L);
        assertThat(analyticsQueryRepository.fetchStudentPlacementTotals(
                new AnalyticsFilter(null, "csai", null, null, null, null)
        ).totalRegistered()).isEqualTo(1L);

        // Verify wrongYearDrive isn't matched for 2027
        assertThat(wrongYearDrive.getId()).isNotNull();
    }

    @Test
    void analyticsFallbackDateFiltering_preservesExactCoalesceBoundarySemantics() {
        Company company = createVerifiedCompany("Analytics Date Corp", "hr@analyticsdate.io");
        PlacementDrive drive = createDrive(company, "Data Engineer", Set.of("IT"), Set.of(2027), DriveStatus.OPEN);
        Student s1 = createStudentWithAcademicRecord("S1", "s1.it27@jecrc.ac.in", "23CON201", DepartmentBranch.IT, 2027);
        Student s2 = createStudentWithAcademicRecord("S2", "s2.it27@jecrc.ac.in", "23CON202", DepartmentBranch.IT, 2027);

        Application a1 = new Application();
        a1.setStudent(s1);
        a1.setDrive(drive);
        a1.setStatus(ApplicationStatus.SELECTED);
        a1 = applicationRepository.saveAndFlush(a1);

        Application a2 = new Application();
        a2.setStudent(s2);
        a2.setDrive(drive);
        a2.setStatus(ApplicationStatus.SELECTED);
        a2 = applicationRepository.saveAndFlush(a2);

        LocalDateTime jan = LocalDateTime.of(2026, 1, 15, 10, 0);
        LocalDateTime may = LocalDateTime.of(2026, 5, 15, 10, 0);

        // Offer 1: explicit releaseDate & respondedAt in May (even if createdAt/updatedAt are outside)
        Offer o1 = buildOffer(a1, new BigDecimal("14.00"), may, may, OfferStatus.ACCEPTED);
        offerRepository.saveAndFlush(o1);

        // Offer 2: NULL releaseDate & NULL respondedAt -> must fall back to createdAt/updatedAt (in Jan)
        Offer o2 = buildOffer(a2, new BigDecimal("10.00"), null, null, OfferStatus.ACCEPTED);
        o2 = offerRepository.saveAndFlush(o2);
        jdbcTemplate.update(
                "update offers set created_at = ?, updated_at = ? where id = ?",
                java.sql.Timestamp.valueOf(jan),
                java.sql.Timestamp.valueOf(jan),
                o2.getId()
        );

        AnalyticsFilter mayOnlyFilter = new AnalyticsFilter(
                null, null, null, null,
                LocalDateTime.of(2026, 5, 1, 0, 0),
                LocalDateTime.of(2026, 5, 31, 23, 59)
        );
        assertThat(analyticsQueryRepository.countFilteredAcceptedOffers(mayOnlyFilter)).isEqualTo(1L);
        assertThat(analyticsQueryRepository.fetchFilteredStudentMaxAcceptedPackages(mayOnlyFilter))
                .containsExactly(new BigDecimal("14.00"));
        assertThat(analyticsQueryRepository.fetchCompanyOfferMetrics(List.of(company.getId()), mayOnlyFilter)
                .get(company.getId()).offersIssued()).isEqualTo(1L);

        AnalyticsFilter janOnlyFilter = new AnalyticsFilter(
                null, null, null, null,
                LocalDateTime.of(2026, 1, 1, 0, 0),
                LocalDateTime.of(2026, 1, 31, 23, 59)
        );
        assertThat(analyticsQueryRepository.countFilteredAcceptedOffers(janOnlyFilter)).isEqualTo(1L);
        assertThat(analyticsQueryRepository.fetchFilteredStudentMaxAcceptedPackages(janOnlyFilter))
                .containsExactly(new BigDecimal("10.00"));
        assertThat(analyticsQueryRepository.fetchMonthlyOffersIssued(janOnlyFilter)).hasSize(1);
        assertThat(analyticsQueryRepository.fetchMonthlyOffersAcceptedAndStudentsPlaced(janOnlyFilter)).hasSize(1);
    }

    @Test
    void studentRepositoryFindAll_avoidsPerStudentAcademicRecordNPlusOneQueries() {
        for (int i = 0; i < 5; i++) {
            createStudentWithAcademicRecord(
                    "Batch Student " + i,
                    "batch." + i + ".it27@jecrc.ac.in",
                    "23CON30" + i,
                    DepartmentBranch.IT,
                    2027
            );
        }

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        Page<Student> page = transactionTemplate.execute(status ->
                studentRepository.findAll((Specification<Student>) null, PageRequest.of(0, 10))
        );

        assertThat(page).isNotNull();
        assertThat(page.getContent()).hasSize(5);
        // Must execute 1 joined query (plus optional count query), never 5 extra academic_records queries
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(2L);
    }

    @Test
    void shouldDefaultDdlAutoToValidateAndPreserveTestProfileCreateDrop() throws IOException {
        Properties defaultProps = new Properties();
        try (InputStream is = new ClassPathResource("application.properties").getInputStream()) {
            defaultProps.load(is);
        }

        Properties testProps = new Properties();
        try (InputStream is = new ClassPathResource("application-test.properties").getInputStream()) {
            testProps.load(is);
        }

        assertThat(defaultProps.getProperty("spring.jpa.hibernate.ddl-auto"))
                .isEqualTo("${JPA_DDL_AUTO:validate}");
        assertThat(testProps.getProperty("spring.jpa.hibernate.ddl-auto"))
                .isEqualTo("create-drop");
    }

    @Test
    void shouldStartBackendWithDdlAutoValidateAgainstIsolatedTestDatabase() {
        try (ConfigurableApplicationContext childContext = new SpringApplicationBuilder(PlacementSystemApplication.class)
                .profiles("test")
                .run(
                        "--spring.jpa.hibernate.ddl-auto=validate",
                        "--server.port=0",
                        "--app.offer.expiry-scheduler-enabled=false",
                        "--app.drive.closure-scheduler-enabled=false",
                        "--app.auth.refresh-token-cleanup.enabled=false"
                )) {
            assertThat(childContext.isRunning()).isTrue();
            assertThat(childContext.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto"))
                    .isEqualTo("validate");
            assertThat(childContext.getEnvironment().getProperty("spring.datasource.url"))
                    .contains("jdbc:h2:mem:placement_test");
        }
    }

    private User createUser(String name, String email, UserRole role, DepartmentBranch branch) {
        User user = new User();
        user.setFullName(name);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode("StrongPass@123"));
        user.setRole(role);
        user.setInstitution(branch != null ? Institution.JECRC_FOUNDATION : null);
        user.setBranch(branch);
        user.setEnabled(true);
        user.setEmailVerified(true);
        return userRepository.saveAndFlush(user);
    }

    private Company createVerifiedCompany(String name, String email) {
        User user = createUser(name + " HR", email, UserRole.COMPANY, null);
        Company company = new Company();
        company.setUser(user);
        company.setCompanyName(name);
        company.setIndustry("Software");
        company.setLocation("Jaipur");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail(email);
        company.setRecruiterInfo(new RecruiterInfo("Recruiter", "Lead", email, "+91 9800011122", null));
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        return companyRepository.saveAndFlush(company);
    }

    private PlacementDrive createDrive(
            Company company,
            String title,
            Set<String> branches,
            Set<Integer> years,
            DriveStatus status
    ) {
        PlacementDrive drive = new PlacementDrive();
        drive.setCompany(company);
        drive.setJobTitle(title);
        drive.setJobDescription("Build reliable enterprise systems.");
        drive.setJobLocation("Jaipur");
        drive.setWorkMode(WorkMode.HYBRID);
        drive.setEmploymentType(EmploymentType.FULL_TIME);
        drive.setMinCgpa(new BigDecimal("7.00"));
        drive.setMaxActiveBacklogs(0);
        drive.setEligibleBranches(branches);
        drive.setEligibleGraduationYears(years);
        drive.setRequiredSkills(Set.of("Java"));
        drive.setVacancies(5);
        drive.setApplicationOpeningDate(LocalDateTime.now().minusDays(1));
        drive.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        drive.setStatus(status);
        return driveRepository.saveAndFlush(drive);
    }

    private Student createStudentWithAcademicRecord(
            String name,
            String email,
            String enrollment,
            DepartmentBranch branch,
            int gradYear
    ) {
        User user = createUser(name, email, UserRole.STUDENT, branch);
        Student student = new Student();
        student.setUser(user);
        student.setCollegeName("JECRC Foundation");
        student.setCourse("B.Tech");
        student.setBranch(branch.getCode());
        student.setEnrollmentNumber(enrollment);
        student.setCurrentSemester(7);
        student.setGraduationYear(gradYear);
        student.setCgpa(new BigDecimal("8.80"));
        student.setActiveBacklogs(0);
        student.setTotalBacklogs(0);
        student.setGender(Gender.MALE);
        student.setVerificationStatus(VerificationStatus.VERIFIED);
        student.setPlacementStatus(PlacementStatus.UNPLACED);
        student.setProfileCompletionPercentage(85);

        AcademicRecord record = new AcademicRecord();
        record.setTenthBoard("CBSE");
        record.setTenthPassingYear(2021);
        record.setTenthPercentage(new BigDecimal("92.00"));
        student.attachAcademicRecord(record);

        return studentRepository.saveAndFlush(student);
    }

    private Offer buildOffer(
            Application app,
            BigDecimal ctcLpa,
            LocalDateTime releaseDate,
            LocalDateTime respondedAt,
            OfferStatus status
    ) {
        Offer offer = new Offer();
        offer.setApplication(app);
        offer.setJobTitle("Software Engineer");
        offer.setEmploymentType(EmploymentType.FULL_TIME);
        offer.setWorkLocation("Jaipur");
        offer.setCtcLpa(ctcLpa);
        offer.setOfferReleaseDate(releaseDate);
        offer.setOfferExpiryDate(LocalDateTime.now().plusDays(15));
        offer.setExpectedJoiningDate(LocalDate.now().plusMonths(3));
        offer.setStatus(status);
        offer.setRespondedAt(respondedAt);
        return offer;
    }
}
