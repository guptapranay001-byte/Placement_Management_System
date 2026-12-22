package com.placement.interview.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.response.PagedResponse;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.interview.dto.*;
import com.placement.interview.entity.*;
import com.placement.interview.service.InterviewService;
import com.placement.security.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(controllers = InterviewController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class InterviewControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private InterviewService interviewService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void interviewEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/interviews/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void adminEndpoints_allowAdminOnlyAndForbidStudentAndCompany() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "branch.cse@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        InterviewResponse response = InterviewResponse.builder()
                .id(10L)
                .status(InterviewStatus.SCHEDULED)
                .build();
        when(interviewService.scheduleInterviewByAdmin(any(), any())).thenReturn(response);
        when(interviewService.listInterviewsForAdmin(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(interviewService.getInterviewForAdmin(any(), eq(10L))).thenReturn(response);
        when(interviewService.updateInterviewByAdmin(any(), eq(10L), any())).thenReturn(response);
        when(interviewService.updateInterviewStatusByAdmin(any(), eq(10L), any())).thenReturn(response);
        when(interviewService.submitFeedbackByAdmin(any(), eq(10L), any())).thenReturn(response);

        ScheduleInterviewRequest scheduleReq = buildScheduleRequest();

        mockMvc.perform(post("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scheduleReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(10));

        mockMvc.perform(get("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/interviews/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/interviews/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildUpdateRequest())))
                .andExpect(status().isOk());

        UpdateInterviewStatusRequest statusReq = new UpdateInterviewStatusRequest();
        statusReq.setStatus(InterviewStatus.COMPLETED);
        mockMvc.perform(patch("/api/v1/interviews/10/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/interviews/10/feedback")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildFeedbackRequest())))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/interviews/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/interviews/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scheduleReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scheduleReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    void companyEndpoints_allowCompanyOnlyAndPropagateOwnershipForbidden() throws Exception {
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");

        InterviewResponse response = InterviewResponse.builder().id(11L).status(InterviewStatus.SCHEDULED).build();
        when(interviewService.scheduleInterviewByCompany(eq(20L), any())).thenReturn(response);
        when(interviewService.listInterviewsForCompany(eq(20L), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(interviewService.getInterviewForCompany(20L, 11L)).thenReturn(response);
        when(interviewService.getInterviewForCompany(20L, 99L)).thenThrow(new ForbiddenOperationException("Not owner"));
        when(interviewService.submitFeedbackByCompany(eq(20L), eq(11L), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildScheduleRequest())))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/interviews/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/interviews/company/11")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/interviews/company/99")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/interviews/company/11/feedback")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildFeedbackRequest())))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/interviews/company/11/feedback")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildFeedbackRequest())))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentEndpoints_allowStudentOnlyAndValidateBadPayloads() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        when(interviewService.listMyInterviews(eq(10L), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(
                        InterviewSummaryResponse.builder().id(12L).roundName("Technical 1").status(InterviewStatus.SCHEDULED).build()
                ))));
        when(interviewService.getMyInterview(10L, 12L))
                .thenReturn(InterviewResponse.builder().id(12L).roundName("Technical 1").build());

        mockMvc.perform(get("/api/v1/interviews/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(12));

        mockMvc.perform(get("/api/v1/interviews/me/12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/interviews/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        // Validation check with admin token & invalid interviewerEmail
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        ScheduleInterviewRequest invalidReq = buildScheduleRequest();
        invalidReq.setInterviewerEmail("not-an-email");
        mockMvc.perform(post("/api/v1/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidReq)))
                .andExpect(status().isBadRequest());
    }

    private void mockBearerAuth(Long userId, String email, UserRole role, String token) {
        User user = new User();
        user.setId(userId);
        user.setFullName(role.name() + " User");
        user.setEmail(email);
        user.setPassword("hashed");
        user.setRole(role);
        user.setEnabled(true);
        UserPrincipal principal = UserPrincipal.from(user);

        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(principal);
        when(jwtService.isTokenValid(token, principal)).thenReturn(true);
    }

    private ScheduleInterviewRequest buildScheduleRequest() {
        ScheduleInterviewRequest req = new ScheduleInterviewRequest();
        req.setApplicationId(5L);
        req.setRoundName("Technical Round 1");
        req.setRoundNumber(1);
        req.setInterviewType(InterviewType.TECHNICAL);
        req.setInterviewMode(InterviewMode.ONLINE);
        req.setScheduledAt(LocalDateTime.now().plusDays(2));
        req.setDurationMinutes(60);
        req.setMeetingLink("https://meet.acme.com/r1");
        req.setInterviewerName("Sonia Rao");
        req.setInterviewerEmail("sonia@acme.com");
        return req;
    }

    private UpdateInterviewRequest buildUpdateRequest() {
        UpdateInterviewRequest req = new UpdateInterviewRequest();
        req.setRoundName("Technical Round 1 Rescheduled");
        req.setRoundNumber(1);
        req.setInterviewType(InterviewType.TECHNICAL);
        req.setInterviewMode(InterviewMode.OFFLINE);
        req.setScheduledAt(LocalDateTime.now().plusDays(3));
        req.setDurationMinutes(60);
        req.setInterviewLocation("Placement Block Hall A");
        req.setInterviewerName("Sonia Rao");
        req.setInterviewerEmail("sonia@acme.com");
        return req;
    }

    private InterviewFeedbackRequest buildFeedbackRequest() {
        InterviewFeedbackRequest req = new InterviewFeedbackRequest();
        req.setTechnicalRating(8);
        req.setCommunicationRating(9);
        req.setProblemSolvingRating(8);
        req.setOverallScore(new BigDecimal("85.00"));
        req.setStrengths("Clean code design");
        req.setRecommendation(InterviewRecommendation.HIRE);
        return req;
    }
}
