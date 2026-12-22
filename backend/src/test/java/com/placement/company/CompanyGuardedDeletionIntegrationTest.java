package com.placement.company;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginPortal;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RefreshTokenRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.entity.RefreshToken;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.company.service.CompanyService;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.PlacementDriveService;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.repository.StudentRepository;
import com.placement.support.CapturingTestMailSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CompanyGuardedDeletionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private CompanyService companyService;
    @Autowired
    private PlacementDriveService driveService;
    @Autowired
    private CapturingTestMailSender mailSender;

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
        mailSender.clear();
    }

    @Test
    void deleteCompany_withPlacementDrive_returnsConflictAndPreservesAllRecords() throws Exception {
        String adminToken = createSuperAdminAndLogin("company.guard.admin1@college.edu");
        AuthTokens companyAuth = registerAndLoginCompany("Guard One HR", "hr@guardone.io");
        long companyUserId = userRepository.findByEmail("hr@guardone.io").orElseThrow().getId();
        long companyId = createCompanyProfile(companyAuth.accessToken(), "Guard One Systems");

        Company company = companyRepository.findById(companyId).orElseThrow();
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        company = companyRepository.saveAndFlush(company);
        long driveId = createDriveForCompany(company).getId();

        mockMvc.perform(delete("/api/v1/companies/{companyId}", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict());

        assertThat(companyRepository.existsById(companyId)).isTrue();
        assertThat(driveRepository.existsById(driveId)).isTrue();
        assertThat(driveRepository.existsByCompanyId(companyId)).isTrue();
        assertThat(userRepository.findById(companyUserId).orElseThrow().isEnabled()).isTrue();
        assertThat(refreshTokenRepository.findAll())
                .anyMatch(rt -> rt.getUser().getId().equals(companyUserId) && !rt.isRevoked());

        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(companyAuth.refreshToken());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isOk());
    }

    @Test
    void deleteCompany_withoutDrives_deletesCompanyDisablesUserRevokesTokensAndExcludesUnprofiledLookup() throws Exception {
        String adminToken = createSuperAdminAndLogin("company.guard.admin2@college.edu");
        String email = "hr@deletablecorp.io";
        AuthTokens companyAuth = registerAndLoginCompany("Deletable Corp HR", email);
        long companyUserId = userRepository.findByEmail(email).orElseThrow().getId();
        long companyId = createCompanyProfile(companyAuth.accessToken(), "Deletable Corp");

        mockMvc.perform(delete("/api/v1/companies/{companyId}", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertThat(companyRepository.existsById(companyId)).isFalse();

        User userAfter = userRepository.findById(companyUserId).orElseThrow();
        assertThat(userAfter.isEnabled()).isFalse();

        List<RefreshToken> tokens = refreshTokenRepository.findAll().stream()
                .filter(rt -> rt.getUser().getId().equals(companyUserId))
                .toList();
        assertThat(tokens).isNotEmpty();
        assertThat(tokens).allMatch(RefreshToken::isRevoked);

        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(companyAuth.refreshToken());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized());

        LoginRequest disabledLogin = new LoginRequest();
        disabledLogin.setEmail(email);
        disabledLogin.setPassword("CompanyPass@123");
        disabledLogin.setExpectedPortal(LoginPortal.COMPANY);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disabledLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        mockMvc.perform(get("/api/v1/companies/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void deleteCompany_whenTransactionRollsBack_preservesCompanyUserStateAndTokens() throws Exception {
        long adminId = createSuperAdmin("company.guard.admin3@college.edu");
        String email = "hr@rollbackcorp.io";
        AuthTokens companyAuth = registerAndLoginCompany("Rollback Corp HR", email);
        long companyUserId = userRepository.findByEmail(email).orElseThrow().getId();
        long companyId = createCompanyProfile(companyAuth.accessToken(), "Rollback Corp");

        transactionTemplate.executeWithoutResult(status -> {
            companyService.deleteCompany(adminId, companyId);
            status.setRollbackOnly();
        });

        assertThat(companyRepository.existsById(companyId)).isTrue();
        assertThat(userRepository.findById(companyUserId).orElseThrow().isEnabled()).isTrue();
        assertThat(refreshTokenRepository.findAll())
                .anyMatch(rt -> rt.getUser().getId().equals(companyUserId) && !rt.isRevoked());

        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(companyAuth.refreshToken());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isOk());
    }

    @Test
    void deleteCompanyVsCreateDrive_whenCreateHoldsLockFirst_deleteBlocksAndReturnsConflict() throws Exception {
        String adminToken = createSuperAdminAndLogin("company.conc.admin1@college.edu");
        AuthTokens companyAuth = registerAndLoginCompany("Conc One HR", "hr@companyconc1.io");
        long companyId = createCompanyProfile(companyAuth.accessToken(), "Conc Company One");
        verifyCompany(companyId);

        CountDownLatch createLockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Void> createFuture = pool.submit(() -> {
                transactionTemplate.executeWithoutResult(status -> {
                    driveService.createDrive(buildDriveRequest(companyId));
                    createLockHeld.countDown();
                    sleepQuietly(200L);
                });
                return null;
            });

            Future<MvcResult> deleteFuture = pool.submit(() -> {
                assertThat(createLockHeld.await(5, TimeUnit.SECONDS)).isTrue();
                return mockMvc.perform(delete("/api/v1/companies/{companyId}", companyId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                        .andReturn();
            });

            createFuture.get(15, TimeUnit.SECONDS);
            MvcResult deleteResult = deleteFuture.get(15, TimeUnit.SECONDS);

            assertThat(deleteResult.getResponse().getStatus()).isEqualTo(409);
            assertThat(companyRepository.existsById(companyId)).isTrue();
            assertThat(driveRepository.existsByCompanyId(companyId)).isTrue();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void deleteCompanyVsCreateDrive_whenDeleteHoldsLockFirst_createBlocksAndReturnsNotFound() throws Exception {
        String adminToken = createSuperAdminAndLogin("company.conc.admin2@college.edu");
        long adminId = userRepository.findByEmail("company.conc.admin2@college.edu").orElseThrow().getId();
        AuthTokens companyAuth = registerAndLoginCompany("Conc Two HR", "hr@companyconc2.io");
        long companyId = createCompanyProfile(companyAuth.accessToken(), "Conc Company Two");
        verifyCompany(companyId);

        CountDownLatch deleteLockHeld = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Void> deleteFuture = pool.submit(() -> {
                transactionTemplate.executeWithoutResult(status -> {
                    companyService.deleteCompany(adminId, companyId);
                    deleteLockHeld.countDown();
                    sleepQuietly(200L);
                });
                return null;
            });

            Future<MvcResult> createFuture = pool.submit(() -> {
                assertThat(deleteLockHeld.await(5, TimeUnit.SECONDS)).isTrue();
                return mockMvc.perform(post("/api/v1/drives")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(buildDriveRequest(companyId))))
                        .andReturn();
            });

            deleteFuture.get(15, TimeUnit.SECONDS);
            MvcResult createResult = createFuture.get(15, TimeUnit.SECONDS);

            assertThat(createResult.getResponse().getStatus()).isEqualTo(404);
            assertThat(createResult.getResponse().getContentAsString()).contains("Company not found");
            assertThat(companyRepository.existsById(companyId)).isFalse();
            assertThat(driveRepository.existsByCompanyId(companyId)).isFalse();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void deleteCompanyVsCreateDrive_simultaneousBarrierRace_neverAllowsBothToSucceedOrServerError() throws Exception {
        for (int round = 0; round < 4; round++) {
            cleanDb();
            String adminToken = createSuperAdminAndLogin("company.race.admin." + round + "@college.edu");
            AuthTokens companyAuth = registerAndLoginCompany("Race HR " + round, "hr" + round + "@comprace.io");
            long companyId = createCompanyProfile(companyAuth.accessToken(), "Race Company " + round);
            verifyCompany(companyId);

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<MvcResult> createFuture = pool.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
                    return mockMvc.perform(post("/api/v1/drives")
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(buildDriveRequest(companyId))))
                            .andReturn();
                });

                Future<MvcResult> deleteFuture = pool.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
                    return mockMvc.perform(delete("/api/v1/companies/{companyId}", companyId)
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                            .andReturn();
                });

                assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
                go.countDown();

                MvcResult createResult = createFuture.get(15, TimeUnit.SECONDS);
                MvcResult deleteResult = deleteFuture.get(15, TimeUnit.SECONDS);

                int createStatus = createResult.getResponse().getStatus();
                int deleteStatus = deleteResult.getResponse().getStatus();
                assertThat(createStatus).isNotEqualTo(500);
                assertThat(deleteStatus).isNotEqualTo(500);

                if (createStatus == 201) {
                    assertThat(deleteStatus).isEqualTo(409);
                    assertThat(companyRepository.existsById(companyId)).isTrue();
                    assertThat(driveRepository.existsByCompanyId(companyId)).isTrue();
                } else {
                    assertThat(createStatus).isEqualTo(404);
                    assertThat(deleteStatus).isEqualTo(200);
                    assertThat(companyRepository.existsById(companyId)).isFalse();
                    assertThat(driveRepository.existsByCompanyId(companyId)).isFalse();
                }
            } finally {
                pool.shutdownNow();
            }
        }
    }

    @Test
    void deleteCompanyVsUpdateDriveReassignment_concurrentBarrier_neverAllowsBothToSucceed() throws Exception {
        // 1. Update reassignment holds Company B lock first -> delete must block and return 409
        String adminToken1 = createSuperAdminAndLogin("company.reassign.admin1@college.edu");
        AuthTokens sourceAuth1 = registerAndLoginCompany("Source One HR", "hr@src1.io");
        long sourceId1 = createCompanyProfile(sourceAuth1.accessToken(), "Source Corp One");
        Company sourceCompany1 = verifyCompany(sourceId1);
        long driveId1 = createDriveForCompany(sourceCompany1).getId();

        AuthTokens targetAuth1 = registerAndLoginCompany("Target One HR", "hr@tgt1.io");
        long targetId1 = createCompanyProfile(targetAuth1.accessToken(), "Target Corp One");
        verifyCompany(targetId1);

        CountDownLatch updateLockHeld = new CountDownLatch(1);
        ExecutorService pool1 = Executors.newFixedThreadPool(2);
        try {
            Future<Void> updateFuture = pool1.submit(() -> {
                transactionTemplate.executeWithoutResult(status -> {
                    driveService.updateDrive(driveId1, buildDriveRequest(targetId1));
                    updateLockHeld.countDown();
                    sleepQuietly(200L);
                });
                return null;
            });
            Future<MvcResult> deleteFuture = pool1.submit(() -> {
                assertThat(updateLockHeld.await(5, TimeUnit.SECONDS)).isTrue();
                return mockMvc.perform(delete("/api/v1/companies/{companyId}", targetId1)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken1))
                        .andReturn();
            });
            updateFuture.get(15, TimeUnit.SECONDS);
            MvcResult deleteResult = deleteFuture.get(15, TimeUnit.SECONDS);
            assertThat(deleteResult.getResponse().getStatus()).isEqualTo(409);
            assertThat(companyRepository.existsById(targetId1)).isTrue();
            assertThat(driveRepository.existsByCompanyId(targetId1)).isTrue();
        } finally {
            pool1.shutdownNow();
        }

        // 2. Simultaneous barrier rounds: reassigning drive onto Company B vs deleting Company B
        for (int round = 0; round < 3; round++) {
            cleanDb();
            String adminToken = createSuperAdminAndLogin("company.reassign.race." + round + "@college.edu");
            AuthTokens sourceAuth = registerAndLoginCompany("Source Race HR " + round, "hr" + round + "@srcrace.io");
            long sourceId = createCompanyProfile(sourceAuth.accessToken(), "Source Race Corp " + round);
            Company sourceCompany = verifyCompany(sourceId);
            long driveId = createDriveForCompany(sourceCompany).getId();

            AuthTokens targetAuth = registerAndLoginCompany("Target Race HR " + round, "hr" + round + "@tgtrace.io");
            long targetId = createCompanyProfile(targetAuth.accessToken(), "Target Race Corp " + round);
            verifyCompany(targetId);

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<MvcResult> updateFuture = pool.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
                    return mockMvc.perform(put("/api/v1/drives/{driveId}", driveId)
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(buildDriveRequest(targetId))))
                            .andReturn();
                });
                Future<MvcResult> deleteFuture = pool.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
                    return mockMvc.perform(delete("/api/v1/companies/{companyId}", targetId)
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                            .andReturn();
                });

                assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
                go.countDown();

                int updateStatus = updateFuture.get(15, TimeUnit.SECONDS).getResponse().getStatus();
                int deleteStatus = deleteFuture.get(15, TimeUnit.SECONDS).getResponse().getStatus();
                assertThat(updateStatus).isNotEqualTo(500);
                assertThat(deleteStatus).isNotEqualTo(500);

                if (updateStatus == 200) {
                    assertThat(deleteStatus).isEqualTo(409);
                    assertThat(companyRepository.existsById(targetId)).isTrue();
                    assertThat(driveRepository.existsByCompanyId(targetId)).isTrue();
                } else {
                    assertThat(updateStatus).isEqualTo(404);
                    assertThat(deleteStatus).isEqualTo(200);
                    assertThat(companyRepository.existsById(targetId)).isFalse();
                    assertThat(driveRepository.existsByCompanyId(targetId)).isFalse();
                    assertThat(driveRepository.findDetailedById(driveId).orElseThrow().getCompany().getId())
                            .isEqualTo(sourceId);
                }
            } finally {
                pool.shutdownNow();
            }
        }
    }

    private long createSuperAdmin(String email) {
        User admin = new User();
        admin.setFullName("Super Admin");
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        admin.setEmailVerified(true);
        return userRepository.saveAndFlush(admin).getId();
    }

    private String createSuperAdminAndLogin(String email) throws Exception {
        createSuperAdmin(email);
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

    private AuthTokens registerAndLoginCompany(String fullName, String email) throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName(fullName);
        req.setEmail(email);
        req.setPassword("CompanyPass@123");
        req.setRole(UserRole.COMPANY);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail(email);
        loginReq.setPassword("CompanyPass@123");
        loginReq.setExpectedPortal(LoginPortal.COMPANY);
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(loginRes.getResponse().getContentAsString()).path("data");
        return new AuthTokens(data.path("accessToken").asText(), data.path("refreshToken").asText());
    }

    private long createCompanyProfile(String companyToken, String companyName) throws Exception {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("Meera Nair");
        recruiter.setDesignation("Talent Lead");
        recruiter.setEmail("meera@corp.io");
        recruiter.setPhone("+91 9811122233");

        CompanyProfileRequest req = new CompanyProfileRequest();
        req.setCompanyName(companyName);
        req.setIndustry("Software");
        req.setWebsite("https://corp.io");
        req.setDescription("Enterprise software engineering.");
        req.setLocation("Jaipur");
        req.setCompanySize(CompanySize.MEDIUM_201_1000);
        req.setContactEmail("careers@corp.io");
        req.setContactNumber("+91 4012345678");
        req.setRecruiterInfo(recruiter);

        MvcResult res = mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private PlacementDrive createDriveForCompany(Company company) {
        PlacementDrive drive = new PlacementDrive();
        drive.setCompany(company);
        drive.setJobTitle("Backend Engineer");
        drive.setJobDescription("Build Java APIs.");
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

    private Company verifyCompany(long companyId) {
        Company company = companyRepository.findById(companyId).orElseThrow();
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        return companyRepository.saveAndFlush(company);
    }

    private PlacementDriveRequest buildDriveRequest(long companyId) {
        PlacementDriveRequest req = new PlacementDriveRequest();
        req.setCompanyId(companyId);
        req.setJobTitle("Backend Engineer");
        req.setJobDescription("Build and scale backend Java services.");
        req.setJobLocation("Jaipur");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("12.00"));
        req.setMinCgpa(new BigDecimal("7.00"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(List.of("CSE", "IT"));
        req.setEligibleGraduationYears(List.of(2027));
        req.setRequiredSkills(List.of("Java", "Spring Boot"));
        req.setVacancies(5);
        req.setApplicationOpeningDate(LocalDateTime.now().minusDays(1));
        req.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        req.setStatus(DriveStatus.OPEN);
        return req;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private record AuthTokens(String accessToken, String refreshToken) {
    }
}
