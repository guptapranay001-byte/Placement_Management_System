package com.placement.resume.controller;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.PayloadTooLargeException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.resume.dto.ResumeDownloadPayload;
import com.placement.resume.dto.ResumeResponse;
import com.placement.resume.dto.ResumeVersionHistoryResponse;
import com.placement.resume.service.ResumeService;
import com.placement.security.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@WebMvcTest(controllers = ResumeController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class ResumeControllerWebMvcTest {

    private static final byte[] PDF_BYTES = "%PDF-1.4\n%%EOF".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ResumeService resumeService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void resumeEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/resumes/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void studentUploadDownloadAndVersions_succeedForStudentRole() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");

        MockMultipartFile file = new MockMultipartFile(
                "file", "cv.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES
        );
        ResumeResponse created = ResumeResponse.builder()
                .id(1L)
                .studentId(5L)
                .originalFilename("cv.pdf")
                .fileSize((long) PDF_BYTES.length)
                .contentType(MediaType.APPLICATION_PDF_VALUE)
                .versionNumber(1)
                .active(true)
                .build();

        when(resumeService.uploadResume(eq(10L), any())).thenReturn(created);

        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.versionNumber").value(1));

        when(resumeService.downloadCurrentResumeForStudent(10L))
                .thenReturn(new ResumeDownloadPayload(
                        new ByteArrayResource(PDF_BYTES), "cv.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES.length
                ));

        mockMvc.perform(get("/api/v1/resumes/me/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("cv.pdf")))
                .andExpect(content().bytes(PDF_BYTES));

        when(resumeService.getVersionHistoryForStudent(10L))
                .thenReturn(ResumeVersionHistoryResponse.builder()
                        .studentId(5L)
                        .activeVersionNumber(1)
                        .totalVersions(1)
                        .versions(List.of(created))
                        .build());

        mockMvc.perform(get("/api/v1/resumes/me/versions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVersions").value(1));
    }

    @Test
    void uploadResume_returns413OnOversizedPayloadAnd400WhenFileMissing() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");

        MockMultipartFile oversized = new MockMultipartFile(
                "file", "large.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES
        );
        when(resumeService.uploadResume(eq(10L), any()))
                .thenThrow(new PayloadTooLargeException("Resume file exceeds maximum allowed size"));

        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .file(oversized)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.status").value(413));

        mockMvc.perform(multipart("/api/v1/resumes/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void roleAccess_forbidsCompanyEverywhereAndIsolatesStudentFromAdminRoutes() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        // COMPANY blocked on both student and admin resume routes
        mockMvc.perform(get("/api/v1/resumes/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/resumes/students/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        // ADMIN blocked on /me, allowed on /students/{id}
        mockMvc.perform(get("/api/v1/resumes/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isForbidden());

        // STUDENT blocked on /students/{id}, allowed on own /me/versions/{id}/download
        mockMvc.perform(get("/api/v1/resumes/students/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());

        when(resumeService.downloadVersionForStudent(10L, 99L))
                .thenThrow(new ForbiddenOperationException("You are not authorized to access another student's resume"));
        mockMvc.perform(get("/api/v1/resumes/me/versions/99/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());

        when(resumeService.downloadCurrentResumeByStudentId(1L, 5L))
                .thenReturn(new ResumeDownloadPayload(
                        new ByteArrayResource(PDF_BYTES), "student5.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES.length
                ));
        mockMvc.perform(get("/api/v1/resumes/students/5/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(PDF_BYTES));

        when(resumeService.downloadVersionByStudentId(1L, 5L, 77L))
                .thenThrow(new ResourceNotFoundException("Resume file is missing from storage"));
        mockMvc.perform(get("/api/v1/resumes/students/5/versions/77/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/resumes/students/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void branchAdminResumeEndpoints_allowReadsAndDownloads_blockCrossBranchAndDelete_andRejectUnauthenticated()
            throws Exception {
        // Unauthenticated access returns 401
        mockMvc.perform(get("/api/v1/resumes/students/5")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/resumes/students/5/versions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/resumes/students/5/download")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/resumes/students/5/versions/77/download")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/resumes/students/5")).andExpect(status().isUnauthorized());

        mockBearerAuth(2L, "branch.it@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");

        ResumeResponse activeMeta = ResumeResponse.builder()
                .id(77L)
                .studentId(5L)
                .originalFilename("it_student.pdf")
                .versionNumber(1)
                .active(true)
                .build();
        when(resumeService.getCurrentResumeByStudentId(2L, 5L)).thenReturn(activeMeta);
        mockMvc.perform(get("/api/v1/resumes/students/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.originalFilename").value("it_student.pdf"));

        when(resumeService.getVersionHistoryByStudentId(2L, 5L))
                .thenReturn(ResumeVersionHistoryResponse.builder()
                        .studentId(5L)
                        .activeVersionNumber(1)
                        .totalVersions(1)
                        .versions(List.of(activeMeta))
                        .build());
        mockMvc.perform(get("/api/v1/resumes/students/5/versions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVersions").value(1));

        when(resumeService.downloadCurrentResumeByStudentId(2L, 5L))
                .thenReturn(new ResumeDownloadPayload(
                        new ByteArrayResource(PDF_BYTES), "it_student.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES.length
                ));
        mockMvc.perform(get("/api/v1/resumes/students/5/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF_BYTES));

        when(resumeService.downloadVersionByStudentId(2L, 5L, 77L))
                .thenReturn(new ResumeDownloadPayload(
                        new ByteArrayResource(PDF_BYTES), "it_student_v1.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES.length
                ));
        mockMvc.perform(get("/api/v1/resumes/students/5/versions/77/download")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF_BYTES));

        when(resumeService.getCurrentResumeByStudentId(2L, 9L))
                .thenThrow(new ForbiddenOperationException("Access denied"));
        mockMvc.perform(get("/api/v1/resumes/students/9")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());

        // BRANCH_ADMIN cannot delete student resumes
        mockMvc.perform(delete("/api/v1/resumes/students/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());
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
}
