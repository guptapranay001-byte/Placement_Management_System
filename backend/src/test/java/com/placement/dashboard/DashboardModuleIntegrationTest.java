package com.placement.dashboard;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.entity.*;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.entity.Notification;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.repository.NotificationRepository;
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
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;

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
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void dashboardsAndAnalytics_returnAccurateMetricsRespectOwnershipAndValidateFilters() throws Exception {
        LocalDateTime now = LocalDateTime.now();

        User adminUser = saveUser("Admin Dash", "admin.phase10@college.edu", UserRole.SUPER_ADMIN);
        Student s1 = saveStudent("s1.phase10@college.edu", "Ishita Verma", "23BCON801", "CSE", 2027,
                VerificationStatus.VERIFIED, PlacementStatus.PLACED, Set.of("Java", "Spring Boot"));
        Student s2 = saveStudent("s2.phase10@college.edu", "Rohan Kapoor", "23BCON802", "IT", 2027,
                VerificationStatus.VERIFIED, PlacementStatus.UNPLACED, Set.of("Java"));
        saveStudent("s3.phase10@college.edu", "OptOut Student", "23BCON803", "CSE", 2026,
                VerificationStatus.VERIFIED, PlacementStatus.OPTED_OUT, Set.of());

        Company acme = saveCompany("hr@acme-p10.com", "Acme Phase10", CompanyVerificationStatus.VERIFIED);
        Company beta = saveCompany("hr@beta-p10.com", "Beta Phase10", CompanyVerificationStatus.PENDING);

        PlacementDrive acmeOpen = saveDrive(acme, "Backend Dev", DriveStatus.OPEN, now.minusDays(1), now.plusDays(10), Set.of("CSE", "IT"), Set.of(2027), Set.of("Java"));
        PlacementDrive acmeClosed = saveDrive(acme, "Platform Dev", DriveStatus.CLOSED, now.minusDays(5), now.minusDays(1), Set.of("CSE"), Set.of(2027), Set.of("Java"));

        Application s1Acme = saveApp(s1, acmeOpen, ApplicationStatus.SELECTED);
        Application s2Acme = saveApp(s2, acmeOpen, ApplicationStatus.SHORTLISTED);

        InterviewFeedback feedback = new InterviewFeedback();
        feedback.setTechnicalRating(9);
        feedback.setOverallScore(new BigDecimal("90.00"));
        feedback.setInterviewRemarks("CONFIDENTIAL_FEEDBACK_TEXT");
        feedback.setRecommendation(InterviewRecommendation.STRONG_HIRE);
        saveInterview(s2Acme, 1, InterviewStatus.SCHEDULED, now.plusDays(2), feedback, "INTERNAL_ONLY_REMARK");
        saveInterview(s1Acme, 1, InterviewStatus.COMPLETED, now.minusDays(2), null, null);

        saveOffer(s1Acme, OfferStatus.ACCEPTED, new BigDecimal("18.00"), now.minusDays(1), now.plusDays(7), now);
        // Unscheduled overdue PENDING offer -> reported as expired everywhere
        saveOffer(s2Acme, OfferStatus.PENDING, new BigDecimal("12.00"), now.minusDays(3), now.minusMinutes(10), null);

        saveNotification(s2.getUser(), "Interview Upcoming", "Round 1 scheduled", NotificationType.INTERVIEW_SCHEDULED);
        saveNotification(s1.getUser(), "Other Student Alert", "Private for S1", NotificationType.OFFER_ACCEPTED);

        String adminToken = login(adminUser.getEmail());
        String s2Token = login(s2.getUser().getEmail());
        String acmeToken = login(acme.getUser().getEmail());
        String betaToken = login(beta.getUser().getEmail());

        // 1. Admin Dashboard
        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentStatistics.totalRegisteredStudents").value(3))
                .andExpect(jsonPath("$.data.studentStatistics.placedStudents").value(1))
                .andExpect(jsonPath("$.data.studentStatistics.optedOutStudents").value(1))
                .andExpect(jsonPath("$.data.offerStatistics.expired").value(1))
                .andExpect(jsonPath("$.data.offerStatistics.pending").value(0))
                .andExpect(jsonPath("$.data.placementStatistics.totalEligibleStudents").value(2))
                .andExpect(jsonPath("$.data.placementStatistics.placementPercentage").value(50.0))
                .andExpect(jsonPath("$.data.placementStatistics.averagePackage").value(18.0));

        // 2. Student Dashboard for s2: eligible open drive = 1, sees only own records, zero confidential feedback leakage
        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + s2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile.studentId").value(s2.getId()))
                .andExpect(jsonPath("$.data.placementDrives.totalCurrentlyOpenDrives").value(1))
                .andExpect(jsonPath("$.data.placementDrives.totalEligibleDrives").value(1))
                .andExpect(jsonPath("$.data.offers.expiredOffers").value(1))
                .andExpect(jsonPath("$.data.recentApplications.length()").value(1))
                .andExpect(jsonPath("$.data.upcomingInterviews.length()").value(1))
                .andExpect(jsonPath("$.data.recentNotifications.length()").value(1))
                .andExpect(jsonPath("$.data.recentNotifications[0].title").value("Interview Upcoming"))
                .andExpect(content().string(not(containsString("CONFIDENTIAL_FEEDBACK_TEXT"))))
                .andExpect(content().string(not(containsString("INTERNAL_ONLY_REMARK"))))
                .andExpect(content().string(not(containsString("Private for S1"))));

        // 3. Company Dashboard isolation: Acme sees own funnel; Beta sees 0 across all funnels
        mockMvc.perform(get("/api/v1/dashboard/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyInfo.companyName").value("Acme Phase10"))
                .andExpect(jsonPath("$.data.placementDrives.totalDrivesCreated").value(2))
                .andExpect(jsonPath("$.data.applications.totalApplicationsReceived").value(2))
                .andExpect(jsonPath("$.data.offers.accepted").value(1))
                .andExpect(jsonPath("$.data.offers.expired").value(1))
                .andExpect(jsonPath("$.data.hiringMetrics.offerAcceptanceRate").value(50.0))
                .andExpect(jsonPath("$.data.hiringMetrics.hiringConversionRate").value(50.0));

        mockMvc.perform(get("/api/v1/dashboard/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyInfo.companyName").value("Beta Phase10"))
                .andExpect(jsonPath("$.data.placementDrives.totalDrivesCreated").value(0))
                .andExpect(jsonPath("$.data.applications.totalApplicationsReceived").value(0));

        // 4. Analytics endpoints + filters + invalid filter 400 + RBAC 403
        mockMvc.perform(get("/api/v1/analytics/placement")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("graduationYear", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRegisteredStudents").value(2))
                .andExpect(jsonPath("$.data.overallPlacementPercentage").value(50.0));

        mockMvc.perform(get("/api/v1/analytics/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("companyId", String.valueOf(acme.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].offersAccepted").value(1));

        mockMvc.perform(get("/api/v1/analytics/packages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.highestCtcLpa").value(18.0))
                .andExpect(jsonPath("$.data.medianCtcLpa").value(18.0));

        mockMvc.perform(get("/api/v1/analytics/recruitment-trends")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("driveId", String.valueOf(acmeOpen.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.monthlyTrends").isNotEmpty());

        mockMvc.perform(get("/api/v1/analytics/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("branch", "CSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalApplications").value(1))
                .andExpect(jsonPath("$.data.selected").value(1));

        // Validation failure: dateFrom > dateTo
        mockMvc.perform(get("/api/v1/analytics/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("dateFrom", now.plusDays(2).toString())
                        .param("dateTo", now.toString()))
                .andExpect(status().isBadRequest());

        // Role enforcement
        mockMvc.perform(get("/api/v1/analytics/packages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + s2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken))
                .andExpect(status().isForbidden());
    }

    private User saveUser(String name, String email, UserRole role) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("StrongPass@123"));
        u.setRole(role);
        u.setEnabled(true);
        return userRepository.saveAndFlush(u);
    }

    private Student saveStudent(
            String email,
            String name,
            String enrollment,
            String branch,
            int gradYear,
            VerificationStatus verification,
            PlacementStatus placement,
            Set<String> skills
    ) {
        User u = saveUser(name, email, UserRole.STUDENT);
        Student s = new Student();
        s.setUser(u);
        s.setCollegeName("JECRC");
        s.setCourse("B.Tech");
        s.setBranch(branch);
        s.setEnrollmentNumber(enrollment);
        s.setCurrentSemester(7);
        s.setGraduationYear(gradYear);
        s.setCgpa(new BigDecimal("8.75"));
        s.setActiveBacklogs(0);
        s.setTotalBacklogs(0);
        s.setSkills(skills);
        s.setVerificationStatus(verification);
        s.setPlacementStatus(placement);
        s.setProfileCompletionPercentage(85);
        return studentRepository.saveAndFlush(s);
    }

    private Company saveCompany(String email, String name, CompanyVerificationStatus status) {
        User u = saveUser(name + " Lead", email, UserRole.COMPANY);
        Company c = new Company();
        c.setUser(u);
        c.setCompanyName(name);
        c.setIndustry("Software");
        c.setLocation("Bengaluru");
        c.setCompanySize(CompanySize.MEDIUM_201_1000);
        c.setContactEmail(email);
        RecruiterInfo ri = new RecruiterInfo();
        ri.setName("HR Lead");
        ri.setEmail(email);
        c.setRecruiterInfo(ri);
        c.setVerificationStatus(status);
        return companyRepository.saveAndFlush(c);
    }

    private PlacementDrive saveDrive(
            Company company,
            String title,
            DriveStatus status,
            LocalDateTime opening,
            LocalDateTime closing,
            Set<String> branches,
            Set<Integer> gradYears,
            Set<String> skills
    ) {
        PlacementDrive d = new PlacementDrive();
        d.setCompany(company);
        d.setJobTitle(title);
        d.setJobDescription("Engineering role");
        d.setJobLocation("Bengaluru");
        d.setWorkMode(WorkMode.HYBRID);
        d.setEmploymentType(EmploymentType.FULL_TIME);
        d.setCtcLpa(new BigDecimal("18.00"));
        d.setMinCgpa(new BigDecimal("7.50"));
        d.setMaxActiveBacklogs(0);
        d.setEligibleBranches(branches);
        d.setEligibleGraduationYears(gradYears);
        d.setRequiredSkills(skills);
        d.setVacancies(5);
        d.setApplicationOpeningDate(opening);
        d.setApplicationClosingDate(closing);
        d.setStatus(status);
        return driveRepository.saveAndFlush(d);
    }

    private Application saveApp(Student student, PlacementDrive drive, ApplicationStatus status) {
        Application a = new Application();
        a.setStudent(student);
        a.setDrive(drive);
        a.setStatus(status);
        return applicationRepository.saveAndFlush(a);
    }

    private void saveInterview(
            Application app,
            int roundNumber,
            InterviewStatus status,
            LocalDateTime scheduledAt,
            InterviewFeedback feedback,
            String internalRemarks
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
        i.setInterviewerEmail("int@acme-p10.com");
        i.setStatus(status);
        i.setFeedback(feedback);
        i.setInternalRemarks(internalRemarks);
        interviewRepository.saveAndFlush(i);
    }

    private void saveOffer(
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
        offerRepository.saveAndFlush(o);
    }

    private void saveNotification(User recipient, String title, String msg, NotificationType type) {
        Notification n = new Notification();
        n.setRecipientUser(recipient);
        n.setTitle(title);
        n.setMessage(msg);
        n.setNotificationType(type);
        notificationRepository.saveAndFlush(n);
    }

    private String login(String email) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword("StrongPass@123");
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }

    @Test
    void studentDashboard_scopesOpenAndEligibleDriveCountsByBranchAndExcludesDisabledOrEmptyDrives() throws Exception {
        LocalDateTime now = LocalDateTime.now();

        Student cseStudent = saveStudent("dash.cse27@jecrc.ac.in", "Dash CSE", "23BCON881", "CSE", 2027,
                VerificationStatus.VERIFIED, PlacementStatus.UNPLACED, Set.of("Java"));
        Student csaiStudent = saveStudent("dash.csai27@jecrc.ac.in", "Dash CSAI", "23BCON882", "CSAI", 2027,
                VerificationStatus.VERIFIED, PlacementStatus.UNPLACED, Set.of("Python"));
        Student unverifiedCse = saveStudent("dash.unv.cse27@jecrc.ac.in", "Dash Unv CSE", "23BCON883", "CSE", 2027,
                VerificationStatus.PENDING, PlacementStatus.UNPLACED, Set.of("Java"));

        Company verifiedEnabled = saveCompany("hr.ver@dashalign.io", "Verified Enabled Co", CompanyVerificationStatus.VERIFIED);
        Company verifiedDisabled = saveCompany("hr.dis@dashalign.io", "Verified Disabled Co", CompanyVerificationStatus.VERIFIED);
        verifiedDisabled.getUser().setEnabled(false);
        userRepository.saveAndFlush(verifiedDisabled.getUser());
        Company unverifiedCo = saveCompany("hr.pen@dashalign.io", "Pending Co", CompanyVerificationStatus.PENDING);

        // Eligible for CSE student
        saveDrive(verifiedEnabled, "CSE Java Role", DriveStatus.OPEN, now.minusHours(2), now.plusDays(4),
                Set.of("CSE"), Set.of(2027), Set.of("Java"));
        // Excluded from eligible (missing skill), included in open for CSE
        saveDrive(verifiedEnabled, "CSE Go Role", DriveStatus.OPEN, now.minusHours(2), now.plusDays(4),
                Set.of("CSE"), Set.of(2027), Set.of("Go"));
        // Separate branch: CSAI only
        saveDrive(verifiedEnabled, "CSAI Python Role", DriveStatus.OPEN, now.minusHours(2), now.plusDays(4),
                Set.of("CSAI"), Set.of(2027), Set.of("Python"));
        // Empty eligibleBranches -> must NEVER count
        saveDrive(verifiedEnabled, "Empty Branches Role", DriveStatus.OPEN, now.minusHours(2), now.plusDays(4),
                Set.of(), Set.of(2027), Set.of());
        // Disabled company -> must NEVER count
        saveDrive(verifiedDisabled, "Disabled CSE Role", DriveStatus.OPEN, now.minusHours(2), now.plusDays(4),
                Set.of("CSE"), Set.of(2027), Set.of("Java"));
        // Unverified company -> must NEVER count
        saveDrive(unverifiedCo, "Unverified CSE Role", DriveStatus.OPEN, now.minusHours(2), now.plusDays(4),
                Set.of("CSE"), Set.of(2027), Set.of("Java"));

        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(cseStudent.getUser().getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.placementDrives.totalCurrentlyOpenDrives").value(2))
                .andExpect(jsonPath("$.data.placementDrives.totalEligibleDrives").value(1));

        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(csaiStudent.getUser().getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.placementDrives.totalCurrentlyOpenDrives").value(1))
                .andExpect(jsonPath("$.data.placementDrives.totalEligibleDrives").value(1));

        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(unverifiedCse.getUser().getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.placementDrives.totalCurrentlyOpenDrives").value(2))
                .andExpect(jsonPath("$.data.placementDrives.totalEligibleDrives").value(0));
    }

    @Test
    void branchAdminDashboard_isolatesAllEightBranchesIncludingCseCsaiAidsAndBlocksGlobalAnalytics() throws Exception {
        LocalDateTime now = LocalDateTime.now();

        User superAdmin = saveUser("Super Admin", "super.pt006@jecrc.ac.in", UserRole.SUPER_ADMIN);
        Company acme = saveCompany("hr.eight@acme-pt006.io", "Acme Eight", CompanyVerificationStatus.VERIFIED);

        // CSE gets 2 drives (1 open + 1 closed); CSAI gets 1 open drive; AIDS gets 1 open drive; others get 0
        saveDrive(acme, "CSE Open", DriveStatus.OPEN, now.minusDays(1), now.plusDays(5),
                Set.of("CSE"), Set.of(2027), Set.of());
        saveDrive(acme, "CSE Closed", DriveStatus.CLOSED, now.minusDays(5), now.minusDays(1),
                Set.of("CSE"), Set.of(2027), Set.of());
        saveDrive(acme, "CSAI Open", DriveStatus.OPEN, now.minusDays(1), now.plusDays(5),
                Set.of("CSAI"), Set.of(2027), Set.of());
        saveDrive(acme, "AIDS Open", DriveStatus.OPEN, now.minusDays(1), now.plusDays(5),
                Set.of("AIDS"), Set.of(2027), Set.of());

        Map<DepartmentBranch, String> branchTokens = new EnumMap<>(DepartmentBranch.class);
        int idx = 1;
        for (DepartmentBranch b : DepartmentBranch.values()) {
            User coord = new User();
            coord.setFullName(b.getCode() + " Coordinator");
            coord.setEmail("coord." + b.getCode().toLowerCase() + "@jecrc.ac.in");
            coord.setPassword(passwordEncoder.encode("StrongPass@123"));
            coord.setRole(UserRole.BRANCH_ADMIN);
            coord.setInstitution(Institution.JECRC_FOUNDATION);
            coord.setBranch(b);
            coord.setEnabled(true);
            coord.setEmailVerified(true);
            userRepository.saveAndFlush(coord);
            branchTokens.put(b, login(coord.getEmail()));

            Student st = saveStudent(
                    "st." + b.getCode().toLowerCase() + "27@jecrc.ac.in",
                    "Student " + b.getCode(),
                    "23EJC9" + String.format("%02d", idx++),
                    b.getCode(),
                    2027,
                    VerificationStatus.VERIFIED,
                    b == DepartmentBranch.CSE ? PlacementStatus.PLACED : PlacementStatus.UNPLACED,
                    Set.of("Java")
            );
            st.getUser().setBranch(b);
            userRepository.saveAndFlush(st.getUser());
        }

        // Verify each of the 8 branch admins sees isolated student & drive KPIs
        for (DepartmentBranch b : DepartmentBranch.values()) {
            int expectedDrives = switch (b) {
                case CSE -> 2;
                case CSAI, AIDS -> 1;
                default -> 0;
            };
            int expectedCurrentlyOpen = (b == DepartmentBranch.CSE || b == DepartmentBranch.CSAI || b == DepartmentBranch.AIDS) ? 1 : 0;
            int expectedPlaced = b == DepartmentBranch.CSE ? 1 : 0;

            mockMvc.perform(get("/api/v1/dashboard/branch-admin")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + branchTokens.get(b)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.assignedBranch").value(b.getCode()))
                    .andExpect(jsonPath("$.data.studentStatistics.totalRegisteredStudents").value(1))
                    .andExpect(jsonPath("$.data.studentStatistics.placedStudents").value(expectedPlaced))
                    .andExpect(jsonPath("$.data.driveStatistics.totalAccessibleDrives").value(expectedDrives))
                    .andExpect(jsonPath("$.data.driveStatistics.currentlyOpenDrives").value(expectedCurrentlyOpen));

            // BRANCH_ADMIN remains strictly blocked from global dashboard, while analytics is branch-scoped
            mockMvc.perform(get("/api/v1/dashboard/admin")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + branchTokens.get(b)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/analytics/placement")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + branchTokens.get(b)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalRegisteredStudents").value(1))
                    .andExpect(jsonPath("$.data.placedStudents").value(expectedPlaced))
                    .andExpect(jsonPath("$.data.branchWisePlacement[0].branch").value(b.getCode()));
            DepartmentBranch otherBranch = (b == DepartmentBranch.CSE) ? DepartmentBranch.CSAI : DepartmentBranch.CSE;
            mockMvc.perform(get("/api/v1/analytics/placement")
                            .param("branch", otherBranch.getCode())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + branchTokens.get(b)))
                    .andExpect(status().isForbidden());
        }

        // SUPER_ADMIN global dashboard still returns all 8 students & all 4 drives, and cannot hit /branch-admin
        String superToken = login(superAdmin.getEmail());
        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentStatistics.totalRegisteredStudents").value(8))
                .andExpect(jsonPath("$.data.driveStatistics.totalDrives").value(4));

        mockMvc.perform(get("/api/v1/dashboard/branch-admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void phase7cAnalytics_endToEndCrossMonthParityAndCompanyDashboardDraftSeparation() throws Exception {
        LocalDateTime aug = LocalDateTime.of(2026, 8, 5, 10, 0);
        LocalDateTime nov = LocalDateTime.of(2026, 11, 15, 10, 0);
        LocalDateTime dec = LocalDateTime.of(2026, 12, 10, 10, 0);

        User superAdmin = saveUser("Super E2E", "super.e2e.p7c@jecrc.ac.in", UserRole.SUPER_ADMIN);
        Student s1 = saveStudent("s1.e2e27@jecrc.ac.in", "Aarav CSE", "23BCON991", "CSE", 2027,
                VerificationStatus.VERIFIED, PlacementStatus.PLACED, Set.of("Java"));
        Student s2 = saveStudent("s2.e2e27@jecrc.ac.in", "Neha CSAI", "23BCON992", "CSAI", 2027,
                VerificationStatus.VERIFIED, PlacementStatus.UNPLACED, Set.of("Python"));
        jdbcTemplate.update("update students set created_at = ? where id in (?, ?)",
                Timestamp.valueOf(aug), s1.getId(), s2.getId());

        Company acme = saveCompany("hr@acme-e2e7c.io", "Acme E2E", CompanyVerificationStatus.VERIFIED);
        PlacementDrive drive = saveDrive(acme, "Platform Engineer", DriveStatus.OPEN, nov.minusDays(2), dec.plusDays(10),
                Set.of("CSE", "CSAI"), Set.of(2027), Set.of());

        Application a1 = saveApp(s1, drive, ApplicationStatus.SELECTED);
        jdbcTemplate.update("update applications set applied_at = ? where id = ?",
                Timestamp.valueOf(nov), a1.getId());
        saveOffer(a1, OfferStatus.ACCEPTED, new BigDecimal("18.00"), nov, dec.plusDays(10), dec);

        Application a2 = saveApp(s2, drive, ApplicationStatus.SELECTED);
        jdbcTemplate.update("update applications set applied_at = ? where id = ?",
                Timestamp.valueOf(dec), a2.getId());
        // DRAFT offer for s2 must NOT inflate Company Dashboard totalOffersIssued
        saveOffer(a2, OfferStatus.DRAFT, new BigDecimal("14.00"), null, dec.plusDays(10), null);

        String superToken = login(superAdmin.getEmail());
        String companyToken = login(acme.getUser().getEmail());

        // Company dashboard: 1 issued offer (excludes DRAFT), 1 draft, 2 totalOffers
        mockMvc.perform(get("/api/v1/dashboard/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.offers.totalOffers").value(2))
                .andExpect(jsonPath("$.data.offers.totalOffersIssued").value(1))
                .andExpect(jsonPath("$.data.offers.draft").value(1))
                .andExpect(jsonPath("$.data.offers.accepted").value(1))
                .andExpect(jsonPath("$.data.hiringMetrics.offerAcceptanceRate").value(100.0));

        // Dec-filtered analytics: offersAccepted=1 matches packages=1 and trends=1, conversion stays <= 100%
        mockMvc.perform(get("/api/v1/analytics/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .param("companyId", String.valueOf(acme.getId()))
                        .param("dateFrom", "2026-12-01T00:00:00")
                        .param("dateTo", "2026-12-31T23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].applicationsReceived").value(1))
                .andExpect(jsonPath("$.data.content[0].offersIssued").value(0))
                .andExpect(jsonPath("$.data.content[0].offersAccepted").value(1))
                .andExpect(jsonPath("$.data.content[0].hiringConversionRate").value(0.0));

        mockMvc.perform(get("/api/v1/analytics/placement")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .param("companyId", String.valueOf(acme.getId()))
                        .param("dateFrom", "2026-12-01T00:00:00")
                        .param("dateTo", "2026-12-31T23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRegisteredStudents").value(2))
                .andExpect(jsonPath("$.data.placedStudents").value(1));
    }
}
