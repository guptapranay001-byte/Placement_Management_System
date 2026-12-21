package com.placement.attendance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.dto.BulkAttendanceRequest;
import com.placement.attendance.dto.BulkAttendanceRequest.BulkAttendanceItem;
import com.placement.attendance.dto.MarkAttendanceRequest;
import com.placement.attendance.dto.UpdateAttendanceRequest;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.support.CapturingTestMailSender;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.dto.DriveStatusUpdateRequest;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.StudentVerificationRequest;
import com.placement.student.dto.UpdateSkillsRequest;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AttendanceModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactionTemplate;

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
    private EmailVerificationOtpRepository emailVerificationOtpRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CapturingTestMailSender capturingTestMailSender;

    @BeforeEach
    @AfterEach
    void cleanDatabaseInForeignKeyOrder() {
        attendanceRepository.deleteAllInBatch();
        notificationRepository.deleteAllInBatch();
        announcementRepository.deleteAllInBatch();
        offerRepository.deleteAllInBatch();
        interviewRepository.deleteAllInBatch();
        applicationRepository.deleteAllInBatch();
        resumeRepository.deleteAllInBatch();
        driveRepository.deleteAllInBatch();
        companyRepository.deleteAllInBatch();
        studentRepository.deleteAllInBatch();
        refreshTokenRepository.deleteAllInBatch();
        emailVerificationOtpRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        capturingTestMailSender.clear();
    }

    @Test
    void fullAttendanceLifecycle_handlesBulkRollbackCorrectionDeletionSummariesAndIsolation() throws Exception {
        String adminToken = createAdminAndLogin("att.admin@college.edu");
        String companyToken = registerAndExtractToken("ABC HR", "hr@abc-att.com", UserRole.COMPANY);
        long companyId = setupVerifiedCompany(adminToken, companyToken, "ABC Technologies");

        String s1Token = registerAndExtractToken("Student A", "sa.att.cse27@jecrc.ac.in", UserRole.STUDENT);
        String s2Token = registerAndExtractToken("Student B", "sb.att.it27@jecrc.ac.in", UserRole.STUDENT);
        String s3Token = registerAndExtractToken("Student C", "sc.att.aids27@jecrc.ac.in", UserRole.STUDENT);
        setupVerifiedStudent(adminToken, s1Token, "23BCON501");
        setupVerifiedStudent(adminToken, s2Token, "23BCON502");
        setupVerifiedStudent(adminToken, s3Token, "23BCON503");

        long drive1Id = createOpenDrive(adminToken, companyId, "Java Developer");
        long drive2Id = createOpenDrive(adminToken, companyId, "Cloud Engineer");

        long app1Drive1 = applyToDrive(s1Token, drive1Id);
        long app2Drive1 = applyToDrive(s2Token, drive1Id);
        long app3Drive1 = applyToDrive(s3Token, drive1Id);
        long app1Drive2 = applyToDrive(s1Token, drive2Id);

        // Close and complete drive1 -> attendance must STILL be allowed for historical/completed drives
        updateDriveStatus(adminToken, drive1Id, DriveStatus.CLOSED);
        updateDriveStatus(adminToken, drive1Id, DriveStatus.COMPLETED);

        // 1. Atomic Bulk Rollback Test: app1 belongs to drive1, app1Drive2 belongs to drive2 -> MUST roll back ALL records!
        BulkAttendanceItem validItem = new BulkAttendanceItem();
        validItem.setApplicationId(app1Drive1);
        validItem.setStatus(AttendanceStatus.PRESENT);
        validItem.setRemarks("CONFIDENTIAL_ADMIN_CHECKIN");

        BulkAttendanceItem mismatchedItem = new BulkAttendanceItem();
        mismatchedItem.setApplicationId(app1Drive2);
        mismatchedItem.setStatus(AttendanceStatus.ABSENT);

        BulkAttendanceRequest badBulk = new BulkAttendanceRequest();
        badBulk.setDriveId(drive1Id);
        badBulk.setAttendanceRecords(List.of(validItem, mismatchedItem));

        mockMvc.perform(post("/api/v1/attendance/bulk")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badBulk)))
                .andExpect(status().isBadRequest());
        assertThat(attendanceRepository.count()).isZero();

        // 2. Valid Bulk Attendance for app1 and app2 on completed drive1 (leaving app3 unmarked!)
        BulkAttendanceItem item2 = new BulkAttendanceItem();
        item2.setApplicationId(app2Drive1);
        item2.setStatus(AttendanceStatus.ABSENT);
        item2.setRemarks("CONFIDENTIAL_ABSENT_NOTE");

        BulkAttendanceRequest goodBulk = new BulkAttendanceRequest();
        goodBulk.setDriveId(drive1Id);
        goodBulk.setAttendanceRecords(List.of(validItem, item2));

        MvcResult bulkRes = mockMvc.perform(post("/api/v1/attendance/bulk")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(goodBulk)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalMarked").value(2))
                .andReturn();
        long att1Id = objectMapper.readTree(bulkRes.getResponse().getContentAsString())
                .path("data").path("records").get(0).path("id").asLong();
        long att2Id = objectMapper.readTree(bulkRes.getResponse().getContentAsString())
                .path("data").path("records").get(1).path("id").asLong();

        // Marking does NOT alter application status
        assertThat(applicationRepository.findById(app1Drive1).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.APPLIED);

        // 3. Duplicate individual attendance rejected (409 Conflict)
        MarkAttendanceRequest dupReq = new MarkAttendanceRequest();
        dupReq.setApplicationId(app1Drive1);
        dupReq.setStatus(AttendanceStatus.ABSENT);
        mockMvc.perform(post("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupReq)))
                .andExpect(status().isConflict());

        // 4. Drive summary with 3 applicants, 2 marked (1 PRESENT, 1 ABSENT, 1 unmarked NOT counted as absent)
        mockMvc.perform(get("/api/v1/attendance/drives/{driveId}/summary", drive1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalApplicants").value(3))
                .andExpect(jsonPath("$.data.totalMarked").value(2))
                .andExpect(jsonPath("$.data.totalPresent").value(1))
                .andExpect(jsonPath("$.data.totalAbsent").value(1))
                .andExpect(jsonPath("$.data.unmarkedCount").value(1))
                .andExpect(jsonPath("$.data.attendanceCompletionPercentage").value(66.67))
                .andExpect(jsonPath("$.data.appearancePercentage").value(33.33));

        // 5. Correction (PUT): mark app2 as PRESENT -> summary updates to 2 PRESENT, 0 ABSENT
        UpdateAttendanceRequest correction = new UpdateAttendanceRequest();
        correction.setStatus(AttendanceStatus.PRESENT);
        correction.setRemarks("CONFIDENTIAL_LATE_ARRIVAL_CLEARED");
        mockMvc.perform(put("/api/v1/attendance/{id}", att2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(correction)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PRESENT"));

        mockMvc.perform(get("/api/v1/attendance/drives/{driveId}/summary", drive1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPresent").value(2))
                .andExpect(jsonPath("$.data.totalAbsent").value(0));

        // 6. Individual mark for app3Drive1, then delete it -> back to unmarked without deleting Application!
        MarkAttendanceRequest singleReq = new MarkAttendanceRequest();
        singleReq.setApplicationId(app3Drive1);
        singleReq.setStatus(AttendanceStatus.ABSENT);
        long att3Id = objectMapper.readTree(mockMvc.perform(post("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(singleReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(delete("/api/v1/attendance/{id}", att3Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertThat(applicationRepository.existsById(app3Drive1)).isTrue();
        assertThat(attendanceRepository.existsById(att3Id)).isFalse();

        // 7. Student history and summary: Student A applied to 2 drives (drive1 PRESENT, drive2 unmarked)
        mockMvc.perform(get("/api/v1/attendance/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + s1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].companyName").value("ABC Technologies"))
                .andExpect(jsonPath("$.data.content[0].status").value("PRESENT"))
                .andExpect(content().string(not(containsString("CONFIDENTIAL"))));

        mockMvc.perform(get("/api/v1/attendance/me/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + s1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalDrivesAppliedFor").value(2))
                .andExpect(jsonPath("$.data.totalDrivesWithAttendanceMarked").value(1))
                .andExpect(jsonPath("$.data.totalDrivesAppearedFor").value(1))
                .andExpect(jsonPath("$.data.totalDrivesMarkedAbsent").value(0))
                .andExpect(jsonPath("$.data.pendingUnmarkedAttendanceCount").value(1))
                .andExpect(jsonPath("$.data.overallAppearancePercentage").value(100.0));

        // 8. Admin filter query + pagination + RBAC rejections
        mockMvc.perform(get("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("driveId", String.valueOf(drive1Id))
                        .param("status", "PRESENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        mockMvc.perform(get("/api/v1/attendance/drives/{driveId}", drive1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // Student cannot access admin attendance details or mark attendance; Company is forbidden everywhere
        mockMvc.perform(get("/api/v1/attendance/{id}", att1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + s1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/attendance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/attendance/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void attendanceEligibilityAndSummaryExclusions_rejectIneligibleStatusesAndPreserveHistory() throws Exception {
        String adminToken = createAdminAndLogin("att.pt005.admin@college.edu");
        String companyToken = registerAndExtractToken("PT005 HR", "hr@pt005-att.com", UserRole.COMPANY);
        long companyId = setupVerifiedCompany(adminToken, companyToken, "PT005 Corp");

        String s1Token = registerAndExtractToken("Student One", "s1.pt005.cse27@jecrc.ac.in", UserRole.STUDENT);
        String s2Token = registerAndExtractToken("Student Two", "s2.pt005.it27@jecrc.ac.in", UserRole.STUDENT);
        String s3Token = registerAndExtractToken("Student Three", "s3.pt005.aids27@jecrc.ac.in", UserRole.STUDENT);
        String s4Token = registerAndExtractToken("Student Four", "s4.pt005.cse27@jecrc.ac.in", UserRole.STUDENT);
        String s5Token = registerAndExtractToken("Student Five", "s5.pt005.it27@jecrc.ac.in", UserRole.STUDENT);
        String s6Token = registerAndExtractToken("Student Six", "s6.pt005.aids27@jecrc.ac.in", UserRole.STUDENT);
        setupVerifiedStudent(adminToken, s1Token, "23BCON601");
        setupVerifiedStudent(adminToken, s2Token, "23BCON602");
        setupVerifiedStudent(adminToken, s3Token, "23BCON603");
        setupVerifiedStudent(adminToken, s4Token, "23BCON604");
        setupVerifiedStudent(adminToken, s5Token, "23BCON605");
        setupVerifiedStudent(adminToken, s6Token, "23BCON606");

        long driveId = createOpenDrive(adminToken, companyId, "Platform Engineer");
        long extraDriveId = createOpenDrive(adminToken, companyId, "Security Engineer");

        long appApplied = applyToDrive(s1Token, driveId);
        long appUnderReview = applyToDrive(s2Token, driveId);
        long appShortlisted = applyToDrive(s3Token, driveId);
        long appSelected = applyToDrive(s4Token, driveId);
        long appWithdrawn = applyToDrive(s5Token, driveId);
        long appRejected = applyToDrive(s6Token, driveId);
        long s1WithdrawnOtherDrive = applyToDrive(s1Token, extraDriveId);

        transactionTemplate.executeWithoutResult(status -> {
            var u = applicationRepository.findById(appUnderReview).orElseThrow();
            u.setStatus(ApplicationStatus.UNDER_REVIEW);
            applicationRepository.saveAndFlush(u);

            var sh = applicationRepository.findById(appShortlisted).orElseThrow();
            sh.setStatus(ApplicationStatus.SHORTLISTED);
            applicationRepository.saveAndFlush(sh);

            var se = applicationRepository.findById(appSelected).orElseThrow();
            se.setStatus(ApplicationStatus.SELECTED);
            applicationRepository.saveAndFlush(se);

            var wd = applicationRepository.findById(appWithdrawn).orElseThrow();
            wd.setStatus(ApplicationStatus.WITHDRAWN);
            applicationRepository.saveAndFlush(wd);

            var rj = applicationRepository.findById(appRejected).orElseThrow();
            rj.setStatus(ApplicationStatus.REJECTED);
            applicationRepository.saveAndFlush(rj);

            var s1Wd = applicationRepository.findById(s1WithdrawnOtherDrive).orElseThrow();
            s1Wd.setStatus(ApplicationStatus.WITHDRAWN);
            applicationRepository.saveAndFlush(s1Wd);
        });

        // 1. Single mark rejected for WITHDRAWN and REJECTED
        for (long ineligibleId : List.of(appWithdrawn, appRejected)) {
            MarkAttendanceRequest badMark = new MarkAttendanceRequest();
            badMark.setApplicationId(ineligibleId);
            badMark.setStatus(AttendanceStatus.PRESENT);
            mockMvc.perform(post("/api/v1/attendance")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(badMark)))
                    .andExpect(status().isBadRequest());
        }
        assertThat(attendanceRepository.count()).isZero();

        // 2. Bulk mark containing eligible + WITHDRAWN/REJECTED fails atomically with 0 partial writes
        BulkAttendanceItem validBulkItem = new BulkAttendanceItem();
        validBulkItem.setApplicationId(appApplied);
        validBulkItem.setStatus(AttendanceStatus.PRESENT);
        BulkAttendanceItem withdrawnBulkItem = new BulkAttendanceItem();
        withdrawnBulkItem.setApplicationId(appWithdrawn);
        withdrawnBulkItem.setStatus(AttendanceStatus.ABSENT);

        BulkAttendanceRequest mixedBulk = new BulkAttendanceRequest();
        mixedBulk.setDriveId(driveId);
        mixedBulk.setAttendanceRecords(List.of(validBulkItem, withdrawnBulkItem));
        mockMvc.perform(post("/api/v1/attendance/bulk")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mixedBulk)))
                .andExpect(status().isBadRequest());
        assertThat(attendanceRepository.count()).isZero();

        // 3. Bulk mark succeeds for all 4 eligible statuses (APPLIED, UNDER_REVIEW, SHORTLISTED, SELECTED)
        BulkAttendanceItem iUnderReview = new BulkAttendanceItem();
        iUnderReview.setApplicationId(appUnderReview);
        iUnderReview.setStatus(AttendanceStatus.PRESENT);
        BulkAttendanceItem iShortlisted = new BulkAttendanceItem();
        iShortlisted.setApplicationId(appShortlisted);
        iShortlisted.setStatus(AttendanceStatus.ABSENT);
        BulkAttendanceItem iSelected = new BulkAttendanceItem();
        iSelected.setApplicationId(appSelected);
        iSelected.setStatus(AttendanceStatus.PRESENT);

        BulkAttendanceRequest eligibleBulk = new BulkAttendanceRequest();
        eligibleBulk.setDriveId(driveId);
        eligibleBulk.setAttendanceRecords(List.of(validBulkItem, iUnderReview, iShortlisted, iSelected));
        MvcResult okBulkRes = mockMvc.perform(post("/api/v1/attendance/bulk")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(eligibleBulk)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalMarked").value(4))
                .andReturn();
        long s2AttendanceId = objectMapper.readTree(okBulkRes.getResponse().getContentAsString())
                .path("data").path("records").get(1).path("id").asLong();

        // 4. Transition s2's previously marked application to REJECTED -> historical row preserved, update rejected, summary updated
        transactionTemplate.executeWithoutResult(status -> {
            var rjLater = applicationRepository.findById(appUnderReview).orElseThrow();
            rjLater.setStatus(ApplicationStatus.REJECTED);
            applicationRepository.saveAndFlush(rjLater);
        });
        assertThat(attendanceRepository.existsById(s2AttendanceId)).isTrue();

        UpdateAttendanceRequest updateOnRejected = new UpdateAttendanceRequest();
        updateOnRejected.setStatus(AttendanceStatus.ABSENT);
        mockMvc.perform(put("/api/v1/attendance/{id}", s2AttendanceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateOnRejected)))
                .andExpect(status().isBadRequest());

        // Drive summary: 3 remaining eligible apps (APPLIED PRESENT, SHORTLISTED ABSENT, SELECTED PRESENT)
        // appWithdrawn, appRejected, and now-REJECTED appUnderReview (with preserved historical row) are excluded
        mockMvc.perform(get("/api/v1/attendance/drives/{driveId}/summary", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalApplicants").value(3))
                .andExpect(jsonPath("$.data.totalMarked").value(3))
                .andExpect(jsonPath("$.data.totalPresent").value(2))
                .andExpect(jsonPath("$.data.totalAbsent").value(1))
                .andExpect(jsonPath("$.data.unmarkedCount").value(0))
                .andExpect(jsonPath("$.data.attendanceCompletionPercentage").value(100.0))
                .andExpect(jsonPath("$.data.appearancePercentage").value(66.67));

        // Student s1 summary excludes s1WithdrawnOtherDrive on extraDriveId
        mockMvc.perform(get("/api/v1/attendance/me/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + s1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalDrivesAppliedFor").value(1))
                .andExpect(jsonPath("$.data.totalDrivesWithAttendanceMarked").value(1))
                .andExpect(jsonPath("$.data.totalDrivesAppearedFor").value(1))
                .andExpect(jsonPath("$.data.totalDrivesMarkedAbsent").value(0))
                .andExpect(jsonPath("$.data.pendingUnmarkedAttendanceCount").value(0))
                .andExpect(jsonPath("$.data.overallAppearancePercentage").value(100.0));
    }

    private void updateDriveStatus(String adminToken, long driveId, DriveStatus statusValue) throws Exception {
        DriveStatusUpdateRequest req = new DriveStatusUpdateRequest();
        req.setStatus(statusValue);
        mockMvc.perform(patch("/api/v1/drives/{id}/status", driveId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
    }

    private long setupVerifiedCompany(String adminToken, String companyToken, String name) throws Exception {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("HR Lead");
        recruiter.setDesignation("Talent Partner");
        recruiter.setEmail("lead@abc-att.com");
        recruiter.setPhone("+919876543210");

        CompanyProfileRequest req = new CompanyProfileRequest();
        req.setCompanyName(name);
        req.setIndustry("Software");
        req.setLocation("Bengaluru");
        req.setCompanySize(CompanySize.MEDIUM_201_1000);
        req.setContactEmail("contact@abc-att.com");
        req.setRecruiterInfo(recruiter);

        long companyId = extractId(mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn());

        CompanyVerificationRequest verify = new CompanyVerificationRequest();
        verify.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify)))
                .andExpect(status().isOk());
        return companyId;
    }

    private void setupVerifiedStudent(String adminToken, String studentToken, String enrollment) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.50"));
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);

        StudentProfileRequest profile = new StudentProfileRequest();
        profile.setAcademicDetails(academic);

        long studentId = extractId(mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profile)))
                .andExpect(status().isCreated())
                .andReturn());

        UpdateSkillsRequest skills = new UpdateSkillsRequest();
        skills.setSkills(List.of("Java", "Spring Boot"));
        mockMvc.perform(patch("/api/v1/students/me/skills")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skills)))
                .andExpect(status().isOk());

        StudentVerificationRequest verify = new StudentVerificationRequest();
        verify.setVerificationStatus(VerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/students/{id}/verification", studentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify)))
                .andExpect(status().isOk());
    }

    private long createOpenDrive(String adminToken, long companyId, String title) throws Exception {
        LocalDateTime now = LocalDateTime.now();
        PlacementDriveRequest req = new PlacementDriveRequest();
        req.setCompanyId(companyId);
        req.setJobTitle(title);
        req.setJobDescription("Build enterprise services.");
        req.setJobLocation("Bengaluru");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("18.00"));
        req.setMinCgpa(new BigDecimal("7.50"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(List.of("CSE", "IT", "AIDS"));
        req.setEligibleGraduationYears(List.of(2027));
        req.setRequiredSkills(List.of("Java"));
        req.setVacancies(5);
        req.setApplicationOpeningDate(now.minusHours(2));
        req.setApplicationClosingDate(now.plusDays(10));
        req.setStatus(DriveStatus.OPEN);

        return extractId(mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private long applyToDrive(String studentToken, long driveId) throws Exception {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(driveId);
        return extractId(mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private String createAdminAndLogin(String email) throws Exception {
        transactionTemplate.executeWithoutResult(status -> {
            if (userRepository.findByEmail(email).isEmpty()) {
                User admin = new User();
                admin.setFullName("Placement Admin");
                admin.setEmail(email);
                admin.setPassword(passwordEncoder.encode("AdminPass@123"));
                admin.setRole(UserRole.SUPER_ADMIN);
                admin.setEnabled(true);
                userRepository.saveAndFlush(admin);
            }
        });
        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("AdminPass@123");
        JsonNode root = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }

    private String registerAndExtractToken(String fullName, String email, UserRole role) throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName(fullName);
        req.setEmail(email);
        req.setPassword("StrongPass@123");
        req.setRole(role);
        String body = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        if (role == UserRole.STUDENT) {
            VerifyEmailRequest verifyReq = new VerifyEmailRequest();
            verifyReq.setEmail(email);
            verifyReq.setOtp(capturingTestMailSender.getLatestOtpFor(email));
            mockMvc.perform(post("/api/v1/auth/verify-email")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(verifyReq)))
                    .andExpect(status().isOk());
            LoginRequest login = new LoginRequest();
            login.setEmail(email);
            login.setPassword("StrongPass@123");
            body = mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(login)))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
        }
        return objectMapper.readTree(body).path("data").path("accessToken").asText();
    }

    private long extractId(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
}
