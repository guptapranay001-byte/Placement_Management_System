package com.placement.interview;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.support.CapturingTestMailSender;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyVerificationRequest;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.interview.dto.*;
import com.placement.interview.entity.*;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.StudentVerificationRequest;
import com.placement.student.dto.UpdateSkillsRequest;
import com.placement.student.entity.VerificationStatus;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InterviewModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private CapturingTestMailSender capturingTestMailSender;

    @Test
    void interviewWorkflow_enforcesSchedulingConflictsOwnershipStatusFeedbackAndMaskingEndToEnd() throws Exception {
        // 1. Seed Admin and login
        User admin = new User();
        admin.setFullName("Placement Officer");
        admin.setEmail("tpo.phase7@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
        String adminToken = loginAndExtractToken("tpo.phase7@college.edu", "AdminPass@123");

        // 2. Register and verify two companies
        String acmeToken = registerAndExtractToken("Acme HR", "hr@acme.p7.com", UserRole.COMPANY);
        long acmeId = createAndVerifyCompany(adminToken, acmeToken, "Acme Phase7");

        String betaToken = registerAndExtractToken("Beta HR", "hr@beta.p7.com", UserRole.COMPANY);
        long betaId = createAndVerifyCompany(adminToken, betaToken, "Beta Phase7");

        // 3. Register and verify two students
        String studentAToken = registerAndExtractToken("Meera Nair", "meera.p7.cse27@jecrc.ac.in", UserRole.STUDENT);
        long studentAId = createAndVerifyStudent(adminToken, studentAToken, "23BCON971");

        String studentBToken = registerAndExtractToken("Kabir Singh", "kabir.p7.ece27@jecrc.ac.in", UserRole.STUDENT);
        createAndVerifyStudent(adminToken, studentBToken, "23BCON972");

        // 4. Create open drives and submit applications
        long acmeDriveId = createOpenDrive(adminToken, acmeId, "Backend Developer");
        long betaDriveId = createOpenDrive(adminToken, betaId, "Systems Engineer");

        long appAAcmeId = applyToDrive(studentAToken, acmeDriveId);
        long appABetaId = applyToDrive(studentAToken, betaDriveId);
        long appBAcmeId = applyToDrive(studentBToken, acmeDriveId);

        // Student B withdraws application -> cannot be scheduled for interviews
        mockMvc.perform(patch("/api/v1/applications/{id}/withdraw", appBAcmeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentBToken))
                .andExpect(status().isOk());

        LocalDateTime slot1Start = LocalDateTime.now().plusDays(2).withHour(10).withMinute(0).withSecond(0).withNano(0);
        ScheduleInterviewRequest withdrawnSchedule = buildScheduleReq(appBAcmeId, 1, slot1Start, 60, InterviewMode.ONLINE);
        mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(withdrawnSchedule)))
                .andExpect(status().isBadRequest());

        // 5. Cross-company rejection when Acme tries scheduling for Beta's application
        ScheduleInterviewRequest crossCompanyReq = buildScheduleReq(appABetaId, 1, slot1Start, 60, InterviewMode.ONLINE);
        mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossCompanyReq)))
                .andExpect(status().isForbidden());

        // 6. Acme schedules Round 1 for Student A
        ScheduleInterviewRequest acmeR1Req = buildScheduleReq(appAAcmeId, 1, slot1Start, 60, InterviewMode.ONLINE);
        MvcResult acmeR1Res = mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(acmeR1Req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.data.meetingLink").value("https://meet.acme.com/round-1"))
                .andReturn();
        long acmeR1Id = extractId(acmeR1Res);

        // Duplicate round 1 blocked (409)
        mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(acmeR1Req)))
                .andExpect(status().isConflict());

        // Beta overlapping schedule (10:30-11:15 overlaps 10:00-11:00) blocked (409)
        ScheduleInterviewRequest overlapReq = buildScheduleReq(
                appABetaId, 1, slot1Start.plusMinutes(30), 45, InterviewMode.OFFLINE
        );
        mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overlapReq)))
                .andExpect(status().isConflict());

        // Beta non-overlapping schedule (11:00-12:00) succeeds
        ScheduleInterviewRequest betaR1Req = buildScheduleReq(
                appABetaId, 1, slot1Start.plusMinutes(60), 60, InterviewMode.OFFLINE
        );
        MvcResult betaR1Res = mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(betaR1Req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.interviewLocation").value("Campus Placement Hall 2"))
                .andReturn();
        long betaR1Id = extractId(betaR1Res);

        // 7. Acme reschedules -> RESCHEDULED, then cancels -> CANCELLED; cannot mark CANCELLED completed
        UpdateInterviewRequest rescheduleReq = buildUpdateReq(1, slot1Start.plusDays(1), 60, InterviewMode.ONLINE);
        mockMvc.perform(put("/api/v1/interviews/company/{id}", acmeR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rescheduleReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESCHEDULED"));

        UpdateInterviewStatusRequest cancelReq = new UpdateInterviewStatusRequest();
        cancelReq.setStatus(InterviewStatus.CANCELLED);
        mockMvc.perform(patch("/api/v1/interviews/company/{id}/status", acmeR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cancelReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        UpdateInterviewStatusRequest completeReq = new UpdateInterviewStatusRequest();
        completeReq.setStatus(InterviewStatus.COMPLETED);
        mockMvc.perform(patch("/api/v1/interviews/company/{id}/status", acmeR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(completeReq)))
                .andExpect(status().isBadRequest());

        // After cancellation, scheduling a replacement Round 1 on the same application succeeds
        ScheduleInterviewRequest replacementReq = buildScheduleReq(
                appAAcmeId, 1, slot1Start.plusDays(2), 60, InterviewMode.ONLINE
        );
        MvcResult replacementRes = mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(replacementReq)))
                .andExpect(status().isCreated())
                .andReturn();
        long replacementR1Id = extractId(replacementRes);

        // Complete replacement Round 1 and submit confidential feedback
        mockMvc.perform(patch("/api/v1/interviews/company/{id}/status", replacementR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(completeReq)))
                .andExpect(status().isOk());

        InterviewFeedbackRequest feedbackReq = new InterviewFeedbackRequest();
        feedbackReq.setTechnicalRating(9);
        feedbackReq.setCommunicationRating(8);
        feedbackReq.setProblemSolvingRating(9);
        feedbackReq.setOverallScore(new BigDecimal("88.50"));
        feedbackReq.setStrengths("Great Java concurrency knowledge");
        feedbackReq.setAreasOfImprovement("More SQL indexing examples");
        feedbackReq.setInterviewRemarks("Recommend for final HR round");
        feedbackReq.setRecommendation(InterviewRecommendation.STRONG_HIRE);

        mockMvc.perform(patch("/api/v1/interviews/company/{id}/feedback", replacementR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(feedbackReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.feedbackSubmitted").value(true))
                .andExpect(jsonPath("$.data.interviewScore").value(88.50))
                .andExpect(jsonPath("$.data.feedback.recommendation").value("STRONG_HIRE"));

        // 8. Student A views own interviews -> confidential feedback & internal remarks masked
        mockMvc.perform(get("/api/v1/interviews/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));

        mockMvc.perform(get("/api/v1/interviews/me/{id}", replacementR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.feedback").doesNotExist())
                .andExpect(jsonPath("$.data.interviewScore").doesNotExist())
                .andExpect(jsonPath("$.data.internalRemarks").doesNotExist())
                .andExpect(jsonPath("$.data.interviewerEmail").doesNotExist());

        // Student B cannot view Student A's interview; Company A cannot access Company B's interview
        mockMvc.perform(get("/api/v1/interviews/me/{id}", replacementR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/interviews/company/{id}", betaR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + acmeToken))
                .andExpect(status().isForbidden());

        // 9. Admin filters and deletes cancelled interview
        mockMvc.perform(get("/api/v1/interviews")
                        .param("studentId", String.valueOf(studentAId))
                        .param("companyId", String.valueOf(acmeId))
                        .param("status", "COMPLETED")
                        .param("search", "meera")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(delete("/api/v1/interviews/{id}", acmeR1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    private ScheduleInterviewRequest buildScheduleReq(
            long applicationId,
            int roundNumber,
            LocalDateTime scheduledAt,
            int durationMinutes,
            InterviewMode mode
    ) {
        ScheduleInterviewRequest req = new ScheduleInterviewRequest();
        req.setApplicationId(applicationId);
        req.setRoundName("Round " + roundNumber);
        req.setRoundNumber(roundNumber);
        req.setInterviewType(InterviewType.TECHNICAL);
        req.setInterviewMode(mode);
        req.setScheduledAt(scheduledAt);
        req.setDurationMinutes(durationMinutes);
        if (mode == InterviewMode.ONLINE) {
            req.setMeetingLink("https://meet.acme.com/round-" + roundNumber);
        } else {
            req.setInterviewLocation("Campus Placement Hall 2");
        }
        req.setInterviewerName("Sonia Rao");
        req.setInterviewerEmail("sonia@acme.com");
        req.setInternalRemarks("Panel internal briefing");
        return req;
    }

    private UpdateInterviewRequest buildUpdateReq(
            int roundNumber,
            LocalDateTime scheduledAt,
            int durationMinutes,
            InterviewMode mode
    ) {
        UpdateInterviewRequest req = new UpdateInterviewRequest();
        req.setRoundName("Rescheduled Round " + roundNumber);
        req.setRoundNumber(roundNumber);
        req.setInterviewType(InterviewType.TECHNICAL);
        req.setInterviewMode(mode);
        req.setScheduledAt(scheduledAt);
        req.setDurationMinutes(durationMinutes);
        req.setMeetingLink("https://meet.acme.com/rescheduled-" + roundNumber);
        req.setInterviewerName("Sonia Rao");
        req.setInterviewerEmail("sonia@acme.com");
        return req;
    }

    private long createAndVerifyCompany(String adminToken, String companyToken, String name) throws Exception {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("HR Lead");
        recruiter.setDesignation("Talent Partner");
        recruiter.setEmail("hr@company.com");
        recruiter.setPhone("+919876543210");

        CompanyProfileRequest req = new CompanyProfileRequest();
        req.setCompanyName(name);
        req.setIndustry("Software");
        req.setLocation("Bengaluru");
        req.setCompanySize(CompanySize.MEDIUM_201_1000);
        req.setContactEmail("contact@" + name.toLowerCase().replace(" ", "") + ".com");
        req.setRecruiterInfo(recruiter);

        MvcResult res = mockMvc.perform(post("/api/v1/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        long companyId = extractId(res);

        CompanyVerificationRequest verify = new CompanyVerificationRequest();
        verify.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/companies/{id}/verification", companyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify)))
                .andExpect(status().isOk());
        return companyId;
    }

    private long createAndVerifyStudent(String adminToken, String studentToken, String enrollment) throws Exception {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.90"));
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);

        StudentProfileRequest req = new StudentProfileRequest();
        req.setAcademicDetails(academic);

        MvcResult res = mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        long studentId = extractId(res);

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
        return studentId;
    }

    private long createOpenDrive(String adminToken, long companyId, String title) throws Exception {
        LocalDateTime now = LocalDateTime.now();
        PlacementDriveRequest req = new PlacementDriveRequest();
        req.setCompanyId(companyId);
        req.setJobTitle(title);
        req.setJobDescription("Build enterprise backend systems.");
        req.setJobLocation("Bengaluru");
        req.setWorkMode(WorkMode.HYBRID);
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setCtcLpa(new BigDecimal("15.00"));
        req.setMinCgpa(new BigDecimal("7.50"));
        req.setMaxActiveBacklogs(0);
        req.setEligibleBranches(List.of("CSE", "IT", "ECE"));
        req.setEligibleGraduationYears(List.of(2027));
        req.setRequiredSkills(List.of("Java"));
        req.setVacancies(5);
        req.setApplicationOpeningDate(now.minusHours(2));
        req.setApplicationClosingDate(now.plusDays(10));
        req.setStatus(DriveStatus.OPEN);

        MvcResult res = mockMvc.perform(post("/api/v1/drives")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return extractId(res);
    }

    private long applyToDrive(String studentToken, long driveId) throws Exception {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(driveId);
        MvcResult res = mockMvc.perform(post("/api/v1/applications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return extractId(res);
    }

    private long extractId(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private String registerAndExtractToken(String fullName, String email, UserRole role) throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName(fullName);
        req.setEmail(email);
        req.setPassword("StrongPass@123");
        req.setRole(role);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        if (role == UserRole.STUDENT) {
            VerifyEmailRequest verifyReq = new VerifyEmailRequest();
            verifyReq.setEmail(email);
            verifyReq.setOtp(capturingTestMailSender.getLatestOtpFor(email));
            mockMvc.perform(post("/api/v1/auth/verify-email")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(verifyReq)))
                    .andExpect(status().isOk());
            return loginAndExtractToken(email, "StrongPass@123");
        }
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }
}
