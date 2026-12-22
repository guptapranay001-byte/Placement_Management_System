package com.placement.student;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginPortal;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RefreshTokenRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.RefreshToken;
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
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.resume.service.ResumeStorageService;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.CertificationDto;
import com.placement.student.dto.EducationDetailsDto;
import com.placement.student.dto.PersonalInfoDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.entity.Gender;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import com.placement.student.service.StudentService;
import com.placement.support.CapturingTestMailSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class StudentGuardedDeletionIntegrationTest {

    @TempDir
    static Path tempResumeStorage;

    @DynamicPropertySource
    static void registerStorageDir(DynamicPropertyRegistry registry) {
        registry.add("app.resume.storage-dir", () -> tempResumeStorage.toAbsolutePath().toString());
        registry.add("app.resume.max-file-size-bytes", () -> "5242880");
    }

    private static final byte[] PDF_BYTES = (
            "%PDF-1.4\n1 0 obj\n<< /Title (Guarded Deletion Resume) >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private StudentService studentService;
    @Autowired
    private ResumeStorageService resumeStorageService;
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
    void cleanDbAndStorage() throws Exception {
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

        if (Files.exists(tempResumeStorage)) {
            try (var walk = Files.walk(tempResumeStorage)) {
                walk.filter(p -> !p.equals(tempResumeStorage))
                        .sorted((a, b) -> b.compareTo(a))
                        .forEach(p -> {
                            try {
                                Files.deleteIfExists(p);
                            } catch (Exception ignored) {
                            }
                        });
            }
        }
    }

    @Test
    void deleteStudent_withApplicationHistory_returnsConflictAndPreservesAllRecords() throws Exception {
        String adminToken = createSuperAdminAndLogin("guard.admin1@college.edu");
        AuthTokens studentAuth = registerVerifyLoginStudent("Guarded Student One", "guarded.one.it27@jecrc.ac.in");
        long studentUserId = userRepository.findByEmail("guarded.one.it27@jecrc.ac.in").orElseThrow().getId();
        long studentId = createFullStudentProfile(studentAuth.accessToken(), "23BCON910");

        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(new MockMultipartFile("file", "resume_v1.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAuth.accessToken()))
                .andExpect(status().isCreated());

        List<Resume> resumesBefore = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId);
        assertThat(resumesBefore).hasSize(1);
        String storageKey = resumesBefore.getFirst().getStorageKey();

        createApplicationForStudent(studentId, resumesBefore.getFirst());

        mockMvc.perform(delete("/api/v1/students/{studentId}", studentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict());

        assertThat(studentRepository.existsById(studentId)).isTrue();
        assertThat(applicationRepository.existsByStudentId(studentId)).isTrue();
        assertThat(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId)).hasSize(1);
        assertThat(Files.exists(resumeStorageService.getRootLocation().resolve(storageKey))).isTrue();
        assertThat(userRepository.findById(studentUserId).orElseThrow().isEnabled()).isTrue();
        assertThat(refreshTokenRepository.findAll())
                .anyMatch(rt -> rt.getUser().getId().equals(studentUserId) && !rt.isRevoked());

        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(studentAuth.refreshToken());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isOk());
    }

    @Test
    void deleteStudent_withoutApplications_cleansProfileResumesFilesDisablesUserAndRevokesTokens() throws Exception {
        String adminToken = createSuperAdminAndLogin("guard.admin2@college.edu");
        String studentEmail = "deletable.student.it27@jecrc.ac.in";
        AuthTokens studentAuth = registerVerifyLoginStudent("Deletable Student", studentEmail);
        long studentUserId = userRepository.findByEmail(studentEmail).orElseThrow().getId();
        long studentId = createFullStudentProfile(studentAuth.accessToken(), "23BCON911");

        // Upload v1 then replace with v2 so multiple resumes + files exist
        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(new MockMultipartFile("file", "v1.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAuth.accessToken()))
                .andExpect(status().isCreated());
        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(new MockMultipartFile("file", "v2.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES))
                        .with(req -> {
                            req.setMethod("PUT");
                            return req;
                        })
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAuth.accessToken()))
                .andExpect(status().isOk());

        List<Resume> resumesBefore = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId);
        assertThat(resumesBefore).hasSize(2);
        assertThat(countStoredPdfFiles()).isEqualTo(2);

        mockMvc.perform(delete("/api/v1/students/{studentId}", studentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertThat(studentRepository.existsById(studentId)).isFalse();
        assertThat(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId)).isEmpty();
        assertThat(countStoredPdfFiles()).isZero();

        User userAfter = userRepository.findById(studentUserId).orElseThrow();
        assertThat(userAfter.isEnabled()).isFalse();

        List<RefreshToken> tokens = refreshTokenRepository.findAll().stream()
                .filter(rt -> rt.getUser().getId().equals(studentUserId))
                .toList();
        assertThat(tokens).isNotEmpty();
        assertThat(tokens).allMatch(RefreshToken::isRevoked);

        // Revoked refresh token and disabled account login must fail
        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(studentAuth.refreshToken());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isUnauthorized());

        LoginRequest disabledLogin = new LoginRequest();
        disabledLogin.setEmail(studentEmail);
        disabledLogin.setPassword("StrongPass@123");
        disabledLogin.setExpectedPortal(LoginPortal.STUDENT);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disabledLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        // Disabled user must never appear in unprofiled student lookup
        mockMvc.perform(get("/api/v1/students/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void deleteStudent_whenTransactionRollsBack_preservesStudentResumesUserTokensAndFiles() throws Exception {
        long adminId = createSuperAdmin("guard.admin3@college.edu");
        String studentEmail = "rollback.student.it27@jecrc.ac.in";
        AuthTokens studentAuth = registerVerifyLoginStudent("Rollback Student", studentEmail);
        long studentUserId = userRepository.findByEmail(studentEmail).orElseThrow().getId();
        long studentId = createFullStudentProfile(studentAuth.accessToken(), "23BCON912");

        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(new MockMultipartFile("file", "rollback_v1.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAuth.accessToken()))
                .andExpect(status().isCreated());

        List<Resume> resumesBefore = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId);
        assertThat(resumesBefore).hasSize(1);
        String storageKey = resumesBefore.getFirst().getStorageKey();

        transactionTemplate.executeWithoutResult(status -> {
            studentService.deleteStudent(adminId, studentId);
            status.setRollbackOnly();
        });

        assertThat(studentRepository.existsById(studentId)).isTrue();
        assertThat(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId)).hasSize(1);
        assertThat(Files.exists(resumeStorageService.getRootLocation().resolve(storageKey))).isTrue();
        assertThat(countStoredPdfFiles()).isEqualTo(1);
        assertThat(userRepository.findById(studentUserId).orElseThrow().isEnabled()).isTrue();
        assertThat(refreshTokenRepository.findAll())
                .anyMatch(rt -> rt.getUser().getId().equals(studentUserId) && !rt.isRevoked());

        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(studentAuth.refreshToken());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshReq)))
                .andExpect(status().isOk());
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

    private AuthTokens registerVerifyLoginStudent(String fullName, String email) throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName(fullName);
        req.setEmail(email);
        req.setPassword("StrongPass@123");
        req.setRole(UserRole.STUDENT);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        VerifyEmailRequest verifyReq = new VerifyEmailRequest();
        verifyReq.setEmail(email);
        verifyReq.setOtp(mailSender.getLatestOtpFor(email));
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk());

        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail(email);
        loginReq.setPassword("StrongPass@123");
        loginReq.setExpectedPortal(LoginPortal.STUDENT);
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = objectMapper.readTree(loginRes.getResponse().getContentAsString()).path("data");
        return new AuthTokens(data.path("accessToken").asText(), data.path("refreshToken").asText());
    }

    private long createFullStudentProfile(String studentToken, String enrollment) throws Exception {
        PersonalInfoDto personal = new PersonalInfoDto();
        personal.setPhone("+91 9876543210");
        personal.setDateOfBirth(LocalDate.of(2005, 5, 12));
        personal.setGender(Gender.FEMALE);
        personal.setAddress("42 Park Street");
        personal.setCity("Jaipur");
        personal.setState("Rajasthan");
        personal.setPincode("302022");

        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC Foundation");
        academic.setCourse("B.Tech");
        academic.setBranch("IT");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.80"));
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);

        EducationDetailsDto education = new EducationDetailsDto();
        education.setTenthBoard("CBSE");
        education.setTenthPassingYear(2021);
        education.setTenthPercentage(new BigDecimal("92.00"));
        education.setTwelfthBoard("CBSE");
        education.setTwelfthPassingYear(2023);
        education.setTwelfthPercentage(new BigDecimal("90.00"));

        CertificationDto cert = new CertificationDto();
        cert.setTitle("AWS Cloud Practitioner");
        cert.setIssuingOrganization("AWS");
        cert.setIssueDate(LocalDate.of(2025, 1, 15));

        StudentProfileRequest req = new StudentProfileRequest();
        req.setPersonalInfo(personal);
        req.setAcademicDetails(academic);
        req.setEducationDetails(education);
        req.setSkills(List.of("Java", "Spring Boot"));
        req.setCertifications(List.of(cert));

        MvcResult res = mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private void createApplicationForStudent(long studentId, Resume resume) {
        User companyUser = new User();
        companyUser.setFullName("Hiring Manager");
        companyUser.setEmail("hr@guardedcorp.io");
        companyUser.setPassword(passwordEncoder.encode("CompanyPass@123"));
        companyUser.setRole(UserRole.COMPANY);
        companyUser.setEnabled(true);
        companyUser.setEmailVerified(true);
        companyUser = userRepository.saveAndFlush(companyUser);

        Company company = new Company();
        company.setUser(companyUser);
        company.setCompanyName("Guarded Corp");
        company.setIndustry("Software");
        company.setLocation("Jaipur");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail("careers@guardedcorp.io");
        company.setRecruiterInfo(new RecruiterInfo(
                "Recruiter One",
                "Talent Lead",
                "recruiter@guardedcorp.io",
                "+91 9800011122",
                null
        ));
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        company = companyRepository.saveAndFlush(company);

        PlacementDrive drive = new PlacementDrive();
        drive.setCompany(company);
        drive.setJobTitle("Software Engineer");
        drive.setJobDescription("Build backend services.");
        drive.setJobLocation("Jaipur");
        drive.setWorkMode(WorkMode.HYBRID);
        drive.setEmploymentType(EmploymentType.FULL_TIME);
        drive.setMinCgpa(new BigDecimal("7.00"));
        drive.setMaxActiveBacklogs(0);
        drive.setEligibleBranches(Set.of("IT"));
        drive.setEligibleGraduationYears(Set.of(2027));
        drive.setVacancies(5);
        drive.setApplicationOpeningDate(LocalDateTime.now().minusDays(1));
        drive.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        drive.setStatus(DriveStatus.OPEN);
        drive = driveRepository.saveAndFlush(drive);

        Student student = studentRepository.findById(studentId).orElseThrow();
        Application application = new Application();
        application.setStudent(student);
        application.setDrive(drive);
        application.setResume(resume);
        application.setStatus(ApplicationStatus.APPLIED);
        applicationRepository.saveAndFlush(application);
    }

    private long countStoredPdfFiles() throws Exception {
        if (!Files.exists(tempResumeStorage)) {
            return 0L;
        }
        try (var stream = Files.walk(tempResumeStorage)) {
            return stream.filter(Files::isRegularFile).count();
        }
    }

    private record AuthTokens(String accessToken, String refreshToken) {
    }
}
