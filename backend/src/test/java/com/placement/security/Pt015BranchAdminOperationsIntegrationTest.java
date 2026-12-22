package com.placement.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.dto.BulkAttendanceRequest;
import com.placement.attendance.dto.BulkAttendanceRequest.BulkAttendanceItem;
import com.placement.attendance.dto.MarkAttendanceRequest;
import com.placement.attendance.dto.UpdateAttendanceRequest;
import com.placement.attendance.entity.Attendance;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.repository.AttendanceRepository;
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
import com.placement.interview.dto.InterviewFeedbackRequest;
import com.placement.interview.dto.ScheduleInterviewRequest;
import com.placement.interview.dto.UpdateInterviewRequest;
import com.placement.interview.dto.UpdateInterviewStatusRequest;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewRecommendation;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.dto.CreateAnnouncementRequest;
import com.placement.notification.dto.UpdateAnnouncementRequest;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.dto.CreateOfferRequest;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.dto.DriveStatusUpdateRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class Pt015BranchAdminOperationsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @Autowired private AttendanceRepository attendanceRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationAnnouncementRepository announcementRepository;
    @Autowired private OfferRepository offerRepository;
    @Autowired private InterviewRepository interviewRepository;
    @Autowired private ApplicationRepository applicationRepository;
    @Autowired private ResumeRepository resumeRepository;
    @Autowired private PlacementDriveRepository driveRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private EmailVerificationOtpRepository otpRepository;
    @Autowired private UserRepository userRepository;

    private User superAdmin;
    private User cseAdmin;
    private User csaiAdmin;
    private User nullBranchAdmin;
    private Student cseStudent;
    private Student csaiStudent;
    private Company acme;
    private Company beta;
    private PlacementDrive sharedDrive;
    private PlacementDrive csaiOnlyDrive;
    private Application cseApp;
    private Application csaiApp;
    private Interview cseInterview;
    private Interview csaiInterview;
    private Offer cseOffer;
    private Offer csaiOffer;
    private Attendance cseAttendance;
    private Attendance csaiAttendance;

    private String superToken;
    private String cseToken;
    private String csaiToken;
    private String nullBranchToken;

    @BeforeEach
    void setUp() {
        cleanDb();

        superAdmin = saveUser("Super Admin", "super.pt015@jecrc.ac.in", UserRole.SUPER_ADMIN, null);
        cseAdmin = saveUser("CSE Branch Admin", "cse.admin.pt015@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.CSE);
        csaiAdmin = saveUser("CSAI Branch Admin", "csai.admin.pt015@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.CSAI);
        nullBranchAdmin = saveUser("Unassigned Admin", "null.admin.pt015@jecrc.ac.in", UserRole.BRANCH_ADMIN, null);

        cseStudent = saveStudent("Aarav CSE", "aarav.cse27.pt015@jecrc.ac.in", "23PT015CSE1", DepartmentBranch.CSE);
        csaiStudent = saveStudent("Diya CSAI", "diya.csai27.pt015@jecrc.ac.in", "23PT015CSAI1", DepartmentBranch.CSAI);

        acme = saveCompany("Acme Corp", "hr@acme-pt015.com");
        beta = saveCompany("Beta Only CSAI", "hr@beta-pt015.com");

        sharedDrive = saveDrive(acme, "Shared SWE", Set.of("CSE", "CSAI"));
        csaiOnlyDrive = saveDrive(beta, "CSAI Research", Set.of("CSAI"));

        cseApp = saveApp(cseStudent, sharedDrive, ApplicationStatus.SHORTLISTED);
        csaiApp = saveApp(csaiStudent, csaiOnlyDrive, ApplicationStatus.SHORTLISTED);

        cseInterview = saveInterview(cseApp, "CSE Round 1", 1, LocalDateTime.now().plusDays(2));
        csaiInterview = saveInterview(csaiApp, "CSAI Round 1", 1, LocalDateTime.now().plusDays(3));

        cseOffer = saveOffer(cseApp, OfferStatus.PENDING, new BigDecimal("18.00"));
        csaiOffer = saveOffer(csaiApp, OfferStatus.PENDING, new BigDecimal("22.00"));

        cseAttendance = saveAttendance(cseApp, superAdmin, AttendanceStatus.PRESENT);
        csaiAttendance = saveAttendance(csaiApp, superAdmin, AttendanceStatus.ABSENT);

        superToken = jwtService.generateAccessToken(UserPrincipal.from(superAdmin));
        cseToken = jwtService.generateAccessToken(UserPrincipal.from(cseAdmin));
        csaiToken = jwtService.generateAccessToken(UserPrincipal.from(csaiAdmin));
        nullBranchToken = jwtService.generateAccessToken(UserPrincipal.from(nullBranchAdmin));
    }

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
    void applications_branchAdminScopedToAssignedBranchAndRejectsCrossBranch() throws Exception {
        mockMvc.perform(get("/api/v1/applications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].branch").value("CSE"));

        // Explicit cross-branch filter or student/drive ID rejected with 403
        mockMvc.perform(get("/api/v1/applications/admin")
                        .param("branch", "CSAI")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/applications/admin")
                        .param("studentId", String.valueOf(csaiStudent.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/applications/admin/drives/{driveId}", csaiOnlyDrive.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/applications/admin/{id}", csaiApp.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());

        // Same-branch read & status update allowed
        UpdateApplicationStatusRequest req = new UpdateApplicationStatusRequest();
        req.setStatus(ApplicationStatus.SELECTED);
        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", cseApp.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SELECTED"));

        // Cross-branch status update rejected
        mockMvc.perform(patch("/api/v1/applications/admin/{id}/status", csaiApp.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        // SUPER_ADMIN sees both branches
        mockMvc.perform(get("/api/v1/applications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void interviews_branchAdminManagesOwnBranch_cannotDeleteOrCrossBranch() throws Exception {
        mockMvc.perform(get("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(cseInterview.getId()));

        mockMvc.perform(get("/api/v1/interviews/{id}", csaiInterview.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/interviews")
                        .param("branch", "CSAI")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());

        // Schedule new round for CSE allowed
        ScheduleInterviewRequest scheduleCse = new ScheduleInterviewRequest();
        scheduleCse.setApplicationId(cseApp.getId());
        scheduleCse.setRoundName("CSE Round 2");
        scheduleCse.setRoundNumber(2);
        scheduleCse.setInterviewType(InterviewType.HR);
        scheduleCse.setInterviewMode(InterviewMode.ONLINE);
        scheduleCse.setScheduledAt(LocalDateTime.now().plusDays(5));
        scheduleCse.setDurationMinutes(45);
        scheduleCse.setMeetingLink("https://meet.example.com/cse-r2");
        scheduleCse.setInterviewerName("Panel");
        scheduleCse.setInterviewerEmail("panel@acme-pt015.com");
        mockMvc.perform(post("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scheduleCse)))
                .andExpect(status().isCreated());

        // Schedule for CSAI blocked
        scheduleCse.setApplicationId(csaiApp.getId());
        scheduleCse.setRoundNumber(3);
        mockMvc.perform(post("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scheduleCse)))
                .andExpect(status().isForbidden());

        // Reschedule, status update, feedback on CSE allowed
        UpdateInterviewRequest reschedule = new UpdateInterviewRequest();
        reschedule.setRoundName("CSE Round 1 Rescheduled");
        reschedule.setRoundNumber(1);
        reschedule.setInterviewType(InterviewType.TECHNICAL);
        reschedule.setInterviewMode(InterviewMode.ONLINE);
        reschedule.setScheduledAt(LocalDateTime.now().plusDays(6));
        reschedule.setDurationMinutes(60);
        reschedule.setMeetingLink("https://meet.example.com/cse-r1-new");
        reschedule.setInterviewerName("Panel");
        reschedule.setInterviewerEmail("panel@acme-pt015.com");
        mockMvc.perform(put("/api/v1/interviews/{id}", cseInterview.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reschedule)))
                .andExpect(status().isOk());

        UpdateInterviewStatusRequest completeReq = new UpdateInterviewStatusRequest();
        completeReq.setStatus(InterviewStatus.COMPLETED);
        mockMvc.perform(patch("/api/v1/interviews/{id}/status", cseInterview.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(completeReq)))
                .andExpect(status().isOk());

        InterviewFeedbackRequest fb = new InterviewFeedbackRequest();
        fb.setTechnicalRating(8);
        fb.setCommunicationRating(8);
        fb.setProblemSolvingRating(8);
        fb.setOverallScore(new BigDecimal("82.00"));
        fb.setStrengths("Strong fundamentals");
        fb.setRecommendation(InterviewRecommendation.HIRE);
        mockMvc.perform(patch("/api/v1/interviews/{id}/feedback", cseInterview.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(fb)))
                .andExpect(status().isOk());

        // Delete stays SUPER_ADMIN-only
        mockMvc.perform(delete("/api/v1/interviews/{id}", cseInterview.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/interviews/{id}", cseInterview.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk());
    }

    @Test
    void offers_branchAdminStrictlyReadOnlyInAssignedBranch() throws Exception {
        mockMvc.perform(get("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(cseOffer.getId()));

        mockMvc.perform(get("/api/v1/offers/{id}", cseOffer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/offers/{id}", csaiOffer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/offers")
                        .param("branch", "CSAI")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());

        CreateOfferRequest createReq = new CreateOfferRequest();
        createReq.setApplicationId(cseApp.getId());
        createReq.setJobTitle("SWE");
        createReq.setEmploymentType(EmploymentType.FULL_TIME);
        createReq.setWorkLocation("Jaipur");
        createReq.setCtcLpa(new BigDecimal("18.00"));
        createReq.setOfferExpiryDate(LocalDateTime.now().plusDays(10));
        createReq.setExpectedJoiningDate(LocalDate.now().plusDays(30));

        mockMvc.perform(post("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/offers/{id}", cseOffer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/offers/{id}/release", cseOffer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/offers/{id}/withdraw", cseOffer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/offers/{id}", cseOffer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void attendance_branchAdminScopedAndMixedBulkRejectedAtomically_cannotDelete() throws Exception {
        // Delete existing attendance so we can test fresh single & bulk marks
        attendanceRepository.deleteAllInBatch();

        // Mixed-branch bulk attendance on the SAME drive rejected atomically with zero rows written
        Application csaiSharedApp = saveApp(csaiStudent, sharedDrive, ApplicationStatus.SHORTLISTED);
        BulkAttendanceItem cseItem = new BulkAttendanceItem();
        cseItem.setApplicationId(cseApp.getId());
        cseItem.setStatus(AttendanceStatus.PRESENT);
        BulkAttendanceItem csaiItem = new BulkAttendanceItem();
        csaiItem.setApplicationId(csaiSharedApp.getId());
        csaiItem.setStatus(AttendanceStatus.PRESENT);

        BulkAttendanceRequest mixedBulk = new BulkAttendanceRequest();
        mixedBulk.setDriveId(sharedDrive.getId());
        mixedBulk.setAttendanceRecords(List.of(cseItem, csaiItem));
        mockMvc.perform(post("/api/v1/attendance/bulk")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mixedBulk)))
                .andExpect(status().isForbidden());
        assertThat(attendanceRepository.count()).isZero();

        // Single mark for own branch succeeds, cross-branch rejected
        MarkAttendanceRequest markCse = new MarkAttendanceRequest();
        markCse.setApplicationId(cseApp.getId());
        markCse.setStatus(AttendanceStatus.PRESENT);
        MvcResult created = mockMvc.perform(post("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(markCse)))
                .andExpect(status().isCreated())
                .andReturn();
        long cseAttId = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();

        MarkAttendanceRequest markCsai = new MarkAttendanceRequest();
        markCsai.setApplicationId(csaiApp.getId());
        markCsai.setStatus(AttendanceStatus.PRESENT);
        mockMvc.perform(post("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(markCsai)))
                .andExpect(status().isForbidden());

        // Update own branch allowed
        UpdateAttendanceRequest upd = new UpdateAttendanceRequest();
        upd.setStatus(AttendanceStatus.ABSENT);
        mockMvc.perform(put("/api/v1/attendance/{id}", cseAttId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(upd)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ABSENT"));

        // Drive summary scoped to branch
        mockMvc.perform(get("/api/v1/attendance/drives/{driveId}/summary", sharedDrive.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalApplicants").value(1));

        // Delete stays SUPER_ADMIN-only
        mockMvc.perform(delete("/api/v1/attendance/{id}", cseAttId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/attendance/{id}", cseAttId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk());
    }

    @Test
    void announcements_branchTokenPreventsCseCsaiLeakage_andSystemLogIsSuperAdminOnly() throws Exception {
        // Branch Admin creates CSE student-only announcement
        CreateAnnouncementRequest cseAnn = CreateAnnouncementRequest.builder()
                .title("CSE Drive Briefing")
                .message("CSE briefing at 10 AM.")
                .notificationType(NotificationType.PLACEMENT_ANNOUNCEMENT)
                .recipientRoles(Set.of(UserRole.STUDENT))
                .build();
        MvcResult cseRes = mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cseAnn)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.recipientCount").value(1))
                .andExpect(jsonPath("$.data.targetRoles").value("STUDENT,BRANCH:CSE"))
                .andReturn();
        long cseAnnId = objectMapper.readTree(cseRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // CSAI Branch Admin creates CSAI student-only announcement
        CreateAnnouncementRequest csaiAnn = CreateAnnouncementRequest.builder()
                .title("CSAI Lab Talk")
                .message("CSAI briefing at 11 AM.")
                .notificationType(NotificationType.GENERAL_ANNOUNCEMENT)
                .recipientRoles(Set.of(UserRole.STUDENT))
                .build();
        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(csaiAnn)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.targetRoles").value("STUDENT,BRANCH:CSAI"));

        // Exact token matching prevents BRANCH:CSE from matching BRANCH:CSAI
        mockMvc.perform(get("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("CSE Drive Briefing"));
        mockMvc.perform(get("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("CSAI Lab Talk"));

        // Cross-branch edit/delete, non-STUDENT role, explicit cross-branch, and cross-branch userId blocked (403)
        UpdateAnnouncementRequest editReq = UpdateAnnouncementRequest.builder()
                .title("Updated CSE Briefing")
                .message("Updated time: 10:30 AM.")
                .notificationType(NotificationType.PLACEMENT_ANNOUNCEMENT)
                .build();
        mockMvc.perform(put("/api/v1/notifications/admin/announcements/{id}", cseAnnId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(editReq)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/notifications/admin/announcements/{id}", cseAnnId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + csaiToken))
                .andExpect(status().isForbidden());

        CreateAnnouncementRequest companyTarget = CreateAnnouncementRequest.builder()
                .title("No Companies").message("Blocked")
                .recipientRoles(Set.of(UserRole.COMPANY)).build();
        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(companyTarget)))
                .andExpect(status().isForbidden());

        CreateAnnouncementRequest crossBranch = CreateAnnouncementRequest.builder()
                .title("No CSAI").message("Blocked")
                .recipientRoles(Set.of(UserRole.STUDENT)).branch("CSAI").build();
        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossBranch)))
                .andExpect(status().isForbidden());

        CreateAnnouncementRequest crossUser = CreateAnnouncementRequest.builder()
                .title("No CSAI User").message("Blocked")
                .recipientUserIds(Set.of(csaiStudent.getUser().getId())).build();
        mockMvc.perform(post("/api/v1/notifications/admin/announcements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossUser)))
                .andExpect(status().isForbidden());

        // Own-branch edit & delete succeed
        mockMvc.perform(put("/api/v1/notifications/admin/announcements/{id}", cseAnnId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(editReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Updated CSE Briefing"));
        mockMvc.perform(delete("/api/v1/notifications/admin/announcements/{id}", cseAnnId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk());

        // System delivery log stays SUPER_ADMIN-only
        mockMvc.perform(get("/api/v1/notifications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/notifications/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk());
    }

    @Test
    void analytics_missingBranchAdmin_andSuperAdminOnlyEndpointsEnforced() throws Exception {
        // CSE analytics strictly returns 1 CSE student and 1 relevant company (Acme, not Beta)
        mockMvc.perform(get("/api/v1/analytics/placement")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRegisteredStudents").value(1))
                .andExpect(jsonPath("$.data.branchWisePlacement[0].branch").value("CSE"));

        mockMvc.perform(get("/api/v1/analytics/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].companyName").value("Acme Corp"));

        mockMvc.perform(get("/api/v1/analytics/packages")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/analytics/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalApplications").value(1));
        mockMvc.perform(get("/api/v1/analytics/recruitment-trends")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isOk());

        // Cross-branch filter rejected with 403
        mockMvc.perform(get("/api/v1/analytics/placement")
                        .param("branch", "CSAI")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());

        // Missing-branch BRANCH_ADMIN fails closed (403) across modules
        for (String path : List.of(
                "/api/v1/applications/admin",
                "/api/v1/interviews",
                "/api/v1/offers",
                "/api/v1/attendance",
                "/api/v1/notifications/admin/announcements",
                "/api/v1/analytics/placement"
        )) {
            mockMvc.perform(get(path)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + nullBranchToken))
                    .andExpect(status().isForbidden());
        }

        // Drives status/cancel, Companies, and AdminUsers remain SUPER_ADMIN-only
        DriveStatusUpdateRequest cancelReq = new DriveStatusUpdateRequest();
        cancelReq.setStatus(DriveStatus.CANCELLED);
        mockMvc.perform(patch("/api/v1/drives/{id}/status", sharedDrive.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());
    }

    private User saveUser(String name, String email, UserRole role, DepartmentBranch branch) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("StrongPass@123"));
        u.setRole(role);
        u.setInstitution(branch != null ? Institution.JECRC_FOUNDATION : null);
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

    private Company saveCompany(String name, String email) {
        User u = saveUser(name + " HR", email, UserRole.COMPANY, null);
        Company c = new Company();
        c.setUser(u);
        c.setCompanyName(name);
        c.setIndustry("Software");
        c.setLocation("Jaipur");
        c.setCompanySize(CompanySize.MEDIUM_201_1000);
        c.setContactEmail(email);
        c.setRecruiterInfo(new RecruiterInfo("Recruiter", "Lead", email, null, null));
        c.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        return companyRepository.saveAndFlush(c);
    }

    private PlacementDrive saveDrive(Company company, String title, Set<String> branches) {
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
        d.setEligibleBranches(branches);
        d.setEligibleGraduationYears(Set.of(2027));
        d.setVacancies(5);
        d.setApplicationOpeningDate(LocalDateTime.now().minusDays(2));
        d.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        d.setStatus(DriveStatus.OPEN);
        return driveRepository.saveAndFlush(d);
    }

    private Application saveApp(Student student, PlacementDrive drive, ApplicationStatus status) {
        Application a = new Application();
        a.setStudent(student);
        a.setDrive(drive);
        a.setStatus(status);
        return applicationRepository.saveAndFlush(a);
    }

    private Interview saveInterview(Application app, String roundName, int roundNo, LocalDateTime at) {
        Interview i = new Interview();
        i.setApplication(app);
        i.setRoundName(roundName);
        i.setRoundNumber(roundNo);
        i.setInterviewType(InterviewType.TECHNICAL);
        i.setInterviewMode(InterviewMode.ONLINE);
        i.setScheduledAt(at);
        i.setDurationMinutes(60);
        i.setMeetingLink("https://meet.example.com/" + roundNo);
        i.setInterviewerName("Panel");
        i.setInterviewerEmail("panel@example.com");
        i.setStatus(InterviewStatus.SCHEDULED);
        return interviewRepository.saveAndFlush(i);
    }

    private Offer saveOffer(Application app, OfferStatus status, BigDecimal ctc) {
        Offer o = new Offer();
        o.setApplication(app);
        o.setJobTitle(app.getDrive().getJobTitle());
        o.setEmploymentType(EmploymentType.FULL_TIME);
        o.setWorkLocation("Bengaluru");
        o.setCtcLpa(ctc);
        o.setOfferReleaseDate(LocalDateTime.now().minusDays(1));
        o.setOfferExpiryDate(LocalDateTime.now().plusDays(10));
        o.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        o.setStatus(status);
        return offerRepository.saveAndFlush(o);
    }

    private Attendance saveAttendance(Application app, User admin, AttendanceStatus status) {
        Attendance a = new Attendance();
        a.setApplication(app);
        a.setAttendanceStatus(status);
        a.setMarkedBy(admin);
        return attendanceRepository.saveAndFlush(a);
    }
}
