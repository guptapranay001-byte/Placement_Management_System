package com.placement.student.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.response.PagedResponse;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.security.*;
import com.placement.student.dto.*;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.service.StudentService;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(controllers = StudentController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class StudentControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private StudentService studentService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void studentMeEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/students/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void createOwnProfile_allowsStudentAndReturns201() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");

        StudentProfileResponse response = StudentProfileResponse.builder()
                .id(1L)
                .userId(10L)
                .fullName("Student One")
                .email("student@college.edu")
                .verificationStatus(VerificationStatus.PENDING)
                .placementStatus(PlacementStatus.UNPLACED)
                .build();

        when(studentService.createOwnProfile(eq(10L), any(StudentProfileRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildMinimalValidRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(1));
    }

    @Test
    void createOwnProfile_rejectsInvalidCgpaWithValidationErrors() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");

        StudentProfileRequest invalid = buildMinimalValidRequest();
        invalid.getAcademicDetails().setCgpa(new BigDecimal("11.50"));
        invalid.getAcademicDetails().setCollegeName("");

        mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors['academicDetails.cgpa']").exists())
                .andExpect(jsonPath("$.validationErrors['academicDetails.collegeName']").exists());
    }

    @Test
    void studentMeEndpoints_forbidAdminAndCompanyRoles() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "hr@company.com", UserRole.COMPANY, "company-token");

        mockMvc.perform(get("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void adminEndpoints_forbidStudentAndAllowAdmin() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());

        StudentSummaryResponse summary = StudentSummaryResponse.builder()
                .id(1L)
                .userId(10L)
                .fullName("Student One")
                .email("student@college.edu")
                .enrollmentNumber("23BCON001")
                .build();
        when(studentService.listStudents(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(summary))));

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].enrollmentNumber").value("23BCON001"));
    }

    @Test
    void adminVerificationAndDelete_workForAdminAndBlockStudent() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");

        StudentVerificationRequest verifyReq = new StudentVerificationRequest();
        verifyReq.setVerificationStatus(VerificationStatus.VERIFIED);
        verifyReq.setVerificationRemarks("Transcripts verified");

        mockMvc.perform(patch("/api/v1/students/1/verification")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isForbidden());

        when(studentService.updateVerificationStatus(eq(1L), any(StudentVerificationRequest.class)))
                .thenReturn(StudentProfileResponse.builder()
                        .id(1L)
                        .verificationStatus(VerificationStatus.VERIFIED)
                        .build());

        mockMvc.perform(patch("/api/v1/students/1/verification")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"));

        mockMvc.perform(delete("/api/v1/students/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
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

    private StudentProfileRequest buildMinimalValidRequest() {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC University");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber("23BCON001");
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.50"));
        academic.setActiveBacklogs(0);

        StudentProfileRequest request = new StudentProfileRequest();
        request.setAcademicDetails(academic);
        return request;
    }
}
