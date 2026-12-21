package com.placement.placement;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.application.service.ApplicationService;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginPortal;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.PlacementDriveService;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.entity.Gender;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PlacementDriveGuardedDeletionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PlacementDriveService driveService;
    @Autowired
    private ApplicationService applicationService;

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
    void deleteDrive_withApplications_returnsConflictAndPreservesDriveAndApplicationHistory() throws Exception {
        String adminToken = createSuperAdminAndLogin("drive.guard.admin1@college.edu");
        Company company = createVerifiedCompany("Drive Guard One", "hr@driveguard1.io");
        PlacementDrive drive = createDrive(company);
        Student student = createStudent("Ananya IT", "ananya.it27@jecrc.ac.in", "23BCON920");

        Application app = new Application();
        app.setStudent(student);
        app.setDrive(drive);
        app.setStatus(ApplicationStatus.APPLIED);
        app = applicationRepository.saveAndFlush(app);

        mockMvc.perform(delete("/api/v1/drives/{driveId}", drive.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict());

        assertThat(driveRepository.existsById(drive.getId())).isTrue();
        assertThat(applicationRepository.existsById(app.getId())).isTrue();
        assertThat(applicationRepository.existsByDriveId(drive.getId())).isTrue();
        assertThat(countCollectionRows("placement_drive_eligible_branches", drive.getId())).isEqualTo(2);
        assertThat(countCollectionRows("placement_drive_graduation_years", drive.getId())).isEqualTo(1);
        assertThat(countCollectionRows("placement_drive_required_skills", drive.getId())).isEqualTo(2);
    }

    @Test
    void deleteDrive_withoutApplications_deletesDriveAndCollectionsAndPreservesCompany() throws Exception {
        String adminToken = createSuperAdminAndLogin("drive.guard.admin2@college.edu");
        Company company = createVerifiedCompany("Drive Guard Two", "hr@driveguard2.io");
        PlacementDrive drive = createDrive(company);
        long driveId = drive.getId();

        assertThat(countCollectionRows("placement_drive_eligible_branches", driveId)).isEqualTo(2);
        assertThat(countCollectionRows("placement_drive_graduation_years", driveId)).isEqualTo(1);
        assertThat(countCollectionRows("placement_drive_required_skills", driveId)).isEqualTo(2);

        mockMvc.perform(delete("/api/v1/drives/{driveId}", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertThat(driveRepository.existsById(driveId)).isFalse();
        assertThat(countCollectionRows("placement_drive_eligible_branches", driveId)).isZero();
        assertThat(countCollectionRows("placement_drive_graduation_years", driveId)).isZero();
        assertThat(countCollectionRows("placement_drive_required_skills", driveId)).isZero();
        assertThat(companyRepository.existsById(company.getId())).isTrue();
    }

    @Test
    void deleteDrive_whenTransactionRollsBack_preservesDriveAndCollections() {
        Company company = createVerifiedCompany("Drive Guard Three", "hr@driveguard3.io");
        PlacementDrive drive = createDrive(company);
        long driveId = drive.getId();

        transactionTemplate.executeWithoutResult(status -> {
            driveService.deleteDrive(driveId);
            status.setRollbackOnly();
        });

        PlacementDrive persisted = driveRepository.findDetailedById(driveId).orElseThrow();
        assertThat(persisted.getJobTitle()).isEqualTo("Software Engineer");
        assertThat(countCollectionRows("placement_drive_eligible_branches", driveId)).isEqualTo(2);
        assertThat(countCollectionRows("placement_drive_graduation_years", driveId)).isEqualTo(1);
        assertThat(countCollectionRows("placement_drive_required_skills", driveId)).isEqualTo(2);
    }

    @Test
    void applyToDriveVsDeleteDrive_whenApplyHoldsLockFirst_deleteBlocksAndReturnsConflict() throws Exception {
        String adminToken = createSuperAdminAndLogin("drive.conc.admin1@college.edu");
        Company company = createVerifiedCompany("Conc Corp One", "hr@conccorp1.io");
        PlacementDrive drive = createDrive(company);
        Student student = createEligibleStudentWithResume("Conc Student One", "conc.one.it27@jecrc.ac.in", "23BCON930");

        CountDownLatch applyLockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Void> applyFuture = pool.submit(() -> {
                transactionTemplate.executeWithoutResult(status -> {
                    ApplyDriveRequest req = new ApplyDriveRequest();
                    req.setDriveId(drive.getId());
                    applicationService.applyToDrive(student.getUser().getId(), req);
                    applyLockHeld.countDown();
                    sleepQuietly(200L);
                });
                return null;
            });

            Future<MvcResult> deleteFuture = pool.submit(() -> {
                assertThat(applyLockHeld.await(5, TimeUnit.SECONDS)).isTrue();
                return mockMvc.perform(delete("/api/v1/drives/{driveId}", drive.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                        .andReturn();
            });

            applyFuture.get(15, TimeUnit.SECONDS);
            MvcResult deleteResult = deleteFuture.get(15, TimeUnit.SECONDS);

            assertThat(deleteResult.getResponse().getStatus()).isEqualTo(409);
            assertThat(driveRepository.existsById(drive.getId())).isTrue();
            assertThat(applicationRepository.existsByStudentIdAndDriveId(student.getId(), drive.getId())).isTrue();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void applyToDriveVsDeleteDrive_whenDeleteHoldsLockFirst_applyBlocksAndReturnsNotFoundWithoutMisleadingDuplicate() throws Exception {
        createSuperAdminAndLogin("drive.conc.admin2@college.edu");
        Company company = createVerifiedCompany("Conc Corp Two", "hr@conccorp2.io");
        PlacementDrive drive = createDrive(company);
        String studentEmail = "conc.two.it27@jecrc.ac.in";
        createEligibleStudentWithResume("Conc Student Two", studentEmail, "23BCON931");
        String studentToken = loginStudent(studentEmail);

        CountDownLatch deleteLockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Void> deleteFuture = pool.submit(() -> {
                transactionTemplate.executeWithoutResult(status -> {
                    driveService.deleteDrive(drive.getId());
                    deleteLockHeld.countDown();
                    sleepQuietly(200L);
                });
                return null;
            });

            Future<MvcResult> applyFuture = pool.submit(() -> {
                assertThat(deleteLockHeld.await(5, TimeUnit.SECONDS)).isTrue();
                ApplyDriveRequest req = new ApplyDriveRequest();
                req.setDriveId(drive.getId());
                return mockMvc.perform(post("/api/v1/applications")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                        .andReturn();
            });

            deleteFuture.get(15, TimeUnit.SECONDS);
            MvcResult applyResult = applyFuture.get(15, TimeUnit.SECONDS);
            String body = applyResult.getResponse().getContentAsString();

            assertThat(applyResult.getResponse().getStatus()).isEqualTo(404);
            assertThat(body).contains("Placement drive not found");
            assertThat(body).doesNotContain("already applied");
            assertThat(driveRepository.existsById(drive.getId())).isFalse();
            assertThat(applicationRepository.count()).isZero();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void applyToDriveVsDeleteDrive_simultaneousBarrierRace_neverAllowsBothToSucceedOrServerError() throws Exception {
        for (int round = 0; round < 4; round++) {
            cleanDb();
            String adminToken = createSuperAdminAndLogin("drive.race.admin." + round + "@college.edu");
            Company company = createVerifiedCompany("Race Corp " + round, "hr" + round + "@racecorp.io");
            PlacementDrive drive = createDrive(company);
            String studentEmail = "race." + round + ".it27@jecrc.ac.in";
            Student student = createEligibleStudentWithResume(
                    "Race Student " + round,
                    studentEmail,
                    "23BCON94" + round
            );
            String studentToken = loginStudent(studentEmail);

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<MvcResult> applyFuture = pool.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
                    ApplyDriveRequest req = new ApplyDriveRequest();
                    req.setDriveId(drive.getId());
                    return mockMvc.perform(post("/api/v1/applications")
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(req)))
                            .andReturn();
                });

                Future<MvcResult> deleteFuture = pool.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
                    return mockMvc.perform(delete("/api/v1/drives/{driveId}", drive.getId())
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                            .andReturn();
                });

                assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
                go.countDown();

                MvcResult applyResult = applyFuture.get(15, TimeUnit.SECONDS);
                MvcResult deleteResult = deleteFuture.get(15, TimeUnit.SECONDS);

                int applyStatus = applyResult.getResponse().getStatus();
                int deleteStatus = deleteResult.getResponse().getStatus();
                assertThat(applyStatus).isNotEqualTo(500);
                assertThat(deleteStatus).isNotEqualTo(500);

                if (applyStatus == 201) {
                    assertThat(deleteStatus).isEqualTo(409);
                    assertThat(driveRepository.existsById(drive.getId())).isTrue();
                    assertThat(applicationRepository.existsByStudentIdAndDriveId(student.getId(), drive.getId())).isTrue();
                } else {
                    assertThat(applyStatus).isEqualTo(404);
                    assertThat(applyResult.getResponse().getContentAsString()).doesNotContain("already applied");
                    assertThat(deleteStatus).isEqualTo(200);
                    assertThat(driveRepository.existsById(drive.getId())).isFalse();
                    assertThat(applicationRepository.count()).isZero();
                }
            } finally {
                pool.shutdownNow();
            }
        }
    }

    private long countCollectionRows(String tableName, long driveId) {
        Long count = jdbcTemplate.queryForObject(
                "select count(*) from " + tableName + " where drive_id = ?",
                Long.class,
                driveId
        );
        return count != null ? count : 0L;
    }

    private String createSuperAdminAndLogin(String email) throws Exception {
        User admin = new User();
        admin.setFullName("Super Admin");
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        admin.setEmailVerified(true);
        userRepository.saveAndFlush(admin);

        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail(email);
        loginReq.setPassword("AdminPass@123");
        loginReq.setExpectedPortal(LoginPortal.ADMIN);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private Company createVerifiedCompany(String companyName, String email) {
        User companyUser = new User();
        companyUser.setFullName(companyName + " HR");
        companyUser.setEmail(email);
        companyUser.setPassword(passwordEncoder.encode("CompanyPass@123"));
        companyUser.setRole(UserRole.COMPANY);
        companyUser.setEnabled(true);
        companyUser.setEmailVerified(true);
        companyUser = userRepository.saveAndFlush(companyUser);

        Company company = new Company();
        company.setUser(companyUser);
        company.setCompanyName(companyName);
        company.setIndustry("Software");
        company.setLocation("Jaipur");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail(email);
        company.setRecruiterInfo(new RecruiterInfo(
                "Lead Recruiter",
                "Campus Lead",
                email,
                "+91 9800011122",
                null
        ));
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        return companyRepository.saveAndFlush(company);
    }

    private PlacementDrive createDrive(Company company) {
        PlacementDrive drive = new PlacementDrive();
        drive.setCompany(company);
        drive.setJobTitle("Software Engineer");
        drive.setJobDescription("Build backend services.");
        drive.setJobLocation("Jaipur");
        drive.setWorkMode(WorkMode.HYBRID);
        drive.setEmploymentType(EmploymentType.FULL_TIME);
        drive.setMinCgpa(new BigDecimal("7.00"));
        drive.setMaxActiveBacklogs(0);
        drive.setEligibleBranches(Set.of("CSE", "IT"));
        drive.setEligibleGraduationYears(Set.of(2027));
        drive.setRequiredSkills(Set.of("Java", "Spring Boot"));
        drive.setVacancies(5);
        drive.setApplicationOpeningDate(LocalDateTime.now().minusDays(1));
        drive.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        drive.setStatus(DriveStatus.OPEN);
        return driveRepository.saveAndFlush(drive);
    }

    private Student createStudent(String name, String email, String enrollment) {
        User user = new User();
        user.setFullName(name);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode("StudentPass@123"));
        user.setRole(UserRole.STUDENT);
        user.setInstitution(Institution.JECRC_FOUNDATION);
        user.setBranch(DepartmentBranch.IT);
        user.setEnabled(true);
        user.setEmailVerified(true);
        user = userRepository.saveAndFlush(user);

        Student student = new Student();
        student.setUser(user);
        student.setCollegeName("JECRC Foundation");
        student.setCourse("B.Tech");
        student.setBranch("IT");
        student.setEnrollmentNumber(enrollment);
        student.setCurrentSemester(7);
        student.setGraduationYear(2027);
        student.setCgpa(new BigDecimal("8.50"));
        student.setActiveBacklogs(0);
        student.setTotalBacklogs(0);
        student.setVerificationStatus(VerificationStatus.VERIFIED);
        student.setPlacementStatus(PlacementStatus.UNPLACED);
        student.setProfileCompletionPercentage(80);
        return studentRepository.saveAndFlush(student);
    }

    private Student createEligibleStudentWithResume(String name, String email, String enrollment) {
        Student student = createStudent(name, email, enrollment);
        student.setSkills(Set.of("Java", "Spring Boot"));
        student = studentRepository.saveAndFlush(student);

        Resume resume = new Resume();
        resume.setStudent(student);
        resume.setOriginalFilename("resume.pdf");
        resume.setStorageFilename("resume-conc.pdf");
        resume.setStorageKey("students/" + student.getId() + "/resume-conc.pdf");
        resume.setFileSize(1024L);
        resume.setContentType("application/pdf");
        resume.setVersionNumber(1);
        resume.setActive(true);
        resumeRepository.saveAndFlush(resume);
        return student;
    }

    private String loginStudent(String email) throws Exception {
        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail(email);
        loginReq.setPassword("StudentPass@123");
        loginReq.setExpectedPortal(LoginPortal.STUDENT);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
