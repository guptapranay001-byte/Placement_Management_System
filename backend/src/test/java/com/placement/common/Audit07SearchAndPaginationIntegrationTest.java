package com.placement.common;

import com.placement.admin.repository.AdminUserSpecifications;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.application.repository.ApplicationSpecifications;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.common.util.SearchLikeSupport;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.company.repository.CompanySpecifications;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.interview.repository.InterviewSpecifications;
import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.repository.NotificationRepository;
import com.placement.notification.repository.NotificationSpecifications;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.offer.repository.OfferSpecifications;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.repository.PlacementDriveSpecifications;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import com.placement.student.repository.StudentSpecifications;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class Audit07SearchAndPaginationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private PlacementDriveRepository driveRepository;
    @Autowired private ApplicationRepository applicationRepository;
    @Autowired private InterviewRepository interviewRepository;
    @Autowired private OfferRepository offerRepository;
    @Autowired private NotificationRepository notificationRepository;

    private String superAdminToken;

    @BeforeEach
    void setUp() {
        cleanAll();
        User admin = saveUser("Super Admin", "super.audit07@jecrc.ac.in", UserRole.SUPER_ADMIN, null);
        superAdminToken = jwtService.generateAccessToken(UserPrincipal.from(admin));
    }

    @AfterEach
    void tearDown() {
        cleanAll();
    }

    private void cleanAll() {
        notificationRepository.deleteAllInBatch();
        offerRepository.deleteAllInBatch();
        interviewRepository.deleteAllInBatch();
        applicationRepository.deleteAllInBatch();
        driveRepository.deleteAllInBatch();
        companyRepository.deleteAllInBatch();
        studentRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void allSpecificationsAndJpqlSearches_treatPercentUnderscoreAndBackslashLiterally() {
        // Branch admins for AdminUserSpecifications
        saveUser("Admin 100% Match", "admin.pct.it@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.IT);
        saveUser("Admin Plain", "admin.plain.cse@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.CSE);

        // Unprofiled users for JPQL unprofiled search
        saveUser("Unprofiled_User", "unprof.under.it27@jecrc.ac.in", UserRole.STUDENT, DepartmentBranch.IT);
        saveUser("Unprofiled Plain", "unprof.plain.it27@jecrc.ac.in", UserRole.STUDENT, DepartmentBranch.IT);
        saveUser("Company\\User", "comp.slash@corp.io", UserRole.COMPANY, null);
        saveUser("Company Plain", "comp.plain@corp.io", UserRole.COMPANY, null);

        // Profiled students
        Student s1 = saveStudent("Aarav 100% Student", "aarav.pct.it27@jecrc.ac.in", "23BCON_01", DepartmentBranch.IT);
        Student s2 = saveStudent("Bhavya Plain", "bhavya.plain.cse27@jecrc.ac.in", "23BCON999", DepartmentBranch.CSE);

        // Companies
        Company c1 = saveCompany("Alpha 100% Corp", "hr@alpha.io", "Jaipur_HQ");
        Company c2 = saveCompany("Beta Plain Labs", "hr@beta.io", "Bengaluru\\South");

        // Drives
        PlacementDrive d1 = saveDrive(c1, "Java_Backend 100%");
        PlacementDrive d2 = saveDrive(c2, "Python Plain");

        // Applications, Interviews, Offers, Notifications
        Application a1 = saveApp(s1, d1);
        Application a2 = saveApp(s2, d2);
        saveInterview(a1, 1, LocalDateTime.now().plusDays(1));
        saveInterview(a2, 1, LocalDateTime.now().plusDays(2));
        saveOffer(a1, "Engineer 100%");
        saveOffer(a2, "Analyst Plain");
        saveNotification(s1.getUser(), "Notice_100%\\Test", "msg");
        saveNotification(s2.getUser(), "Plain Notice", "msg");

        // 1. AdminUserSpecifications: "%" matches only the 100% admin
        assertThat(userRepository.findAll(AdminUserSpecifications.filterAdmins(null, null, null, "%")))
                .extracting(User::getEmail)
                .containsExactly("admin.pct.it@jecrc.ac.in");

        // 2. StudentSpecifications: "_" matches only 23BCON_01, not 23BCON999
        assertThat(studentRepository.findAll(StudentSpecifications.filterBy(null, null, null, null, null, null, "_01")))
                .extracting(Student::getEnrollmentNumber)
                .containsExactly("23BCON_01");
        // Empty/null returns both
        assertThat(studentRepository.findAll(StudentSpecifications.filterBy(null, null, null, null, null, null, "   ")))
                .hasSize(2);

        // 3. CompanySpecifications: search "%" and location "\\" / "_"
        assertThat(companyRepository.findAll(CompanySpecifications.filterBy(null, null, null, null, "%")))
                .extracting(Company::getCompanyName)
                .containsExactly("Alpha 100% Corp");
        assertThat(companyRepository.findAll(CompanySpecifications.filterBy(null, "\\south", null, null, null)))
                .extracting(Company::getCompanyName)
                .containsExactly("Beta Plain Labs");

        // 4. PlacementDriveSpecifications: case-insensitive literal "%" and "_"
        assertThat(driveRepository.findAll(PlacementDriveSpecifications.filterForAdmin(
                null, null, null, null, null, null, null, "java_backend")))
                .extracting(PlacementDrive::getJobTitle)
                .containsExactly("Java_Backend 100%");

        // 5. ApplicationSpecifications
        assertThat(applicationRepository.findAll(ApplicationSpecifications.filterForAdmin(
                null, null, null, null, null, null, null, null, "100%")))
                .hasSize(1);

        // 6. InterviewSpecifications
        assertThat(interviewRepository.findAll(InterviewSpecifications.filterForAdmin(
                null, null, null, null, null, null, null, null, null, "_01", null)))
                .hasSize(1);

        // 7. OfferSpecifications
        assertThat(offerRepository.findAll(OfferSpecifications.filterForAdmin(
                null, null, null, null, null, null, null, null, null, null, null, "100%", null, LocalDateTime.now())))
                .extracting(Offer::getJobTitle)
                .containsExactly("Engineer 100%");

        // 8. NotificationSpecifications (user & admin)
        assertThat(notificationRepository.findAll(NotificationSpecifications.filterForUser(
                s1.getUser().getId(), null, null, null, null, "%\\test")))
                .hasSize(1);
        assertThat(notificationRepository.findAll(NotificationSpecifications.filterForAdmin(
                null, null, null, null, null, null, "%\\test")))
                .hasSize(1);

        // 9. JPQL unprofiled user searches
        assertThat(studentRepository.findUnprofiledStudentUsers(
                null, SearchLikeSupport.toContainsPattern("unprofiled_"), PageRequest.of(0, 10)).getContent())
                .extracting(User::getEmail)
                .containsExactly("unprof.under.it27@jecrc.ac.in");
        assertThat(companyRepository.findUnprofiledCompanyUsers(
                SearchLikeSupport.toContainsPattern("company\\"), PageRequest.of(0, 10)).getContent())
                .extracting(User::getEmail)
                .containsExactly("comp.slash@corp.io");
    }

    @Test
    void paginationOffsetOverflow_returnsHttp400AcrossCriteriaAndJpaEndpoints_whileNormalPaginationWorks() throws Exception {
        saveStudent("Student One", "s1.page.it27@jecrc.ac.in", "23BCON101", DepartmentBranch.IT);

        // Normal pagination works
        mockMvc.perform(get("/api/v1/students")
                        .param("page", "0")
                        .param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1));

        // Offset > Integer.MAX_VALUE (30,000,000 * 100 = 3,000,000,000) returns 400 instead of 500
        for (String endpoint : new String[]{
                "/api/v1/students",
                "/api/v1/companies",
                "/api/v1/drives",
                "/api/v1/applications/admin"
        }) {
            mockMvc.perform(get(endpoint)
                            .param("page", "30000000")
                            .param("size", "100")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value("Requested page offset exceeds maximum supported range"));
        }

        // Sort allowlist remains enforced
        mockMvc.perform(get("/api/v1/students")
                        .param("sort", "unknownField,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken))
                .andExpect(status().isBadRequest());
    }

    private User saveUser(String name, String email, UserRole role, DepartmentBranch branch) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("SecretPass123!"));
        u.setRole(role);
        u.setInstitution(role == UserRole.COMPANY ? null : Institution.JECRC_FOUNDATION);
        u.setBranch(branch);
        u.setEnabled(true);
        u.setEmailVerified(true);
        return userRepository.saveAndFlush(u);
    }

    private Student saveStudent(String name, String email, String enrollment, DepartmentBranch branch) {
        User u = saveUser(name, email, UserRole.STUDENT, branch);
        Student s = new Student();
        s.setUser(u);
        s.setCollegeName("JECRC Foundation");
        s.setCourse("B.Tech");
        s.setBranch(branch.getCode());
        s.setEnrollmentNumber(enrollment);
        s.setCurrentSemester(7);
        s.setGraduationYear(2027);
        s.setCgpa(new BigDecimal("8.50"));
        s.setActiveBacklogs(0);
        s.setTotalBacklogs(0);
        s.setVerificationStatus(VerificationStatus.VERIFIED);
        s.setPlacementStatus(PlacementStatus.UNPLACED);
        return studentRepository.saveAndFlush(s);
    }

    private Company saveCompany(String name, String email, String location) {
        User u = saveUser(name + " HR", email, UserRole.COMPANY, null);
        Company c = new Company();
        c.setUser(u);
        c.setCompanyName(name);
        c.setIndustry("Software");
        c.setLocation(location);
        c.setCompanySize(CompanySize.MEDIUM_201_1000);
        c.setContactEmail(email);
        c.setRecruiterInfo(new RecruiterInfo("Recruiter", "Lead", email, null, null));
        c.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        return companyRepository.saveAndFlush(c);
    }

    private PlacementDrive saveDrive(Company company, String title) {
        PlacementDrive d = new PlacementDrive();
        d.setCompany(company);
        d.setJobTitle(title);
        d.setJobDescription("Engineering role");
        d.setJobLocation("Jaipur");
        d.setWorkMode(WorkMode.HYBRID);
        d.setEmploymentType(EmploymentType.FULL_TIME);
        d.setCtcLpa(new BigDecimal("12.00"));
        d.setMinCgpa(new BigDecimal("7.00"));
        d.setMaxActiveBacklogs(0);
        d.setEligibleBranches(Set.of("IT", "CSE"));
        d.setEligibleGraduationYears(Set.of(2027));
        d.setVacancies(5);
        d.setApplicationOpeningDate(LocalDateTime.now().minusDays(2));
        d.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        d.setStatus(DriveStatus.OPEN);
        return driveRepository.saveAndFlush(d);
    }

    private Application saveApp(Student student, PlacementDrive drive) {
        Application a = new Application();
        a.setStudent(student);
        a.setDrive(drive);
        a.setStatus(ApplicationStatus.SELECTED);
        return applicationRepository.saveAndFlush(a);
    }

    private Interview saveInterview(Application app, int round, LocalDateTime at) {
        Interview i = new Interview();
        i.setApplication(app);
        i.setRoundName("Round " + round);
        i.setRoundNumber(round);
        i.setInterviewType(InterviewType.TECHNICAL);
        i.setInterviewMode(InterviewMode.ONLINE);
        i.setScheduledAt(at);
        i.setDurationMinutes(60);
        i.setMeetingLink("https://meet.example.com/" + round);
        i.setInterviewerName("Panel");
        i.setInterviewerEmail("panel@example.com");
        i.setStatus(InterviewStatus.SCHEDULED);
        return interviewRepository.saveAndFlush(i);
    }

    private Offer saveOffer(Application app, String title) {
        Offer o = new Offer();
        o.setApplication(app);
        o.setJobTitle(title);
        o.setEmploymentType(EmploymentType.FULL_TIME);
        o.setWorkLocation("Jaipur");
        o.setCtcLpa(new BigDecimal("12.00"));
        o.setOfferReleaseDate(LocalDateTime.now().minusDays(1));
        o.setOfferExpiryDate(LocalDateTime.now().plusDays(10));
        o.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        o.setStatus(OfferStatus.PENDING);
        return offerRepository.saveAndFlush(o);
    }

    private Notification saveNotification(User recipient, String title, String message) {
        Notification n = new Notification();
        n.setRecipientUser(recipient);
        n.setTitle(title);
        n.setMessage(message);
        n.setNotificationType(NotificationType.SYSTEM_NOTIFICATION);
        n.setEventKey("AUDIT07:" + recipient.getId() + ":" + title);
        return notificationRepository.saveAndFlush(n);
    }
}
