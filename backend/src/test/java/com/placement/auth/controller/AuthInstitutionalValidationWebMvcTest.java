package com.placement.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.AuthResponse;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.UserSummaryResponse;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.AuthRateLimiterService;
import com.placement.auth.service.AuthService;
import com.placement.auth.service.GoogleOAuthService;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.security.CustomAccessDeniedHandler;
import com.placement.security.CustomUserDetailsService;
import com.placement.security.JwtAuthenticationEntryPoint;
import com.placement.security.JwtAuthenticationFilter;
import com.placement.security.JwtService;
import com.placement.security.SecurityErrorResponseWriter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(controllers = AuthController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class AuthInstitutionalValidationWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private AuthRateLimiterService authRateLimiterService;

    @MockitoBean
    private GoogleOAuthService googleOAuthService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void registerStudent_rejectsPersonalGmailWithFieldValidationError() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Pranay Gupta");
        req.setEmail("pranay@gmail.com");
        req.setPassword("StrongPass@123");
        req.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.email").exists());

        verifyNoInteractions(authService);
    }

    @Test
    void registerStudent_rejectsInvalidFoundationBranchWithFieldValidationError() throws Exception {
        for (String email : new String[]{"rohan.civil27@jecrc.ac.in", "rohan.ai27@jecrc.ac.in"}) {
            RegisterRequest req = new RegisterRequest();
            req.setFullName("Rohan Verma");
            req.setEmail(email);
            req.setPassword("StrongPass@123");
            req.setRole(UserRole.STUDENT);

            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.validationErrors.email").exists());
        }

        verifyNoInteractions(authService);
    }

    @Test
    void registerStudent_rejectsJecrcUniversityEmailWithFieldValidationErrorWhenDisabled() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Ananya Jain");
        req.setEmail("ananya@jecrcu.edu.in");
        req.setPassword("StrongPass@123");
        req.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.email").exists());

        verifyNoInteractions(authService);
    }

    @Test
    void registerStudent_acceptsFoundationEmailAndExposesInstitutionAndBranch() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Pranay Gupta");
        req.setEmail("pranay.gupta.it27@jecrc.ac.in");
        req.setPassword("StrongPass@123");
        req.setRole(UserRole.STUDENT);

        when(authService.register(any(RegisterRequest.class))).thenReturn(
                AuthResponse.builder()
                        .accessToken("access-jwt")
                        .refreshToken("refresh-jwt")
                        .tokenType("Bearer")
                        .expiresIn(900)
                        .user(UserSummaryResponse.builder()
                                .id(11L)
                                .fullName("Pranay Gupta")
                                .email("pranay.gupta.it27@jecrc.ac.in")
                                .role(UserRole.STUDENT)
                                .institution(Institution.JECRC_FOUNDATION)
                                .branch(DepartmentBranch.IT)
                                .enabled(true)
                                .createdAt(LocalDateTime.now())
                                .build())
                        .build()
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.user.branch").value("IT"));
    }

    @Test
    void registerCompany_allowsPersonalOrCorporateDomainWithoutInstitutionalRestriction() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Acme Recruiter");
        req.setEmail("recruiter@gmail.com");
        req.setPassword("StrongPass@123");
        req.setRole(UserRole.COMPANY);

        when(authService.register(any(RegisterRequest.class))).thenReturn(
                AuthResponse.builder()
                        .accessToken("access-jwt")
                        .refreshToken("refresh-jwt")
                        .tokenType("Bearer")
                        .expiresIn(900)
                        .user(UserSummaryResponse.builder()
                                .id(12L)
                                .fullName("Acme Recruiter")
                                .email("recruiter@gmail.com")
                                .role(UserRole.COMPANY)
                                .institution(null)
                                .enabled(true)
                                .createdAt(LocalDateTime.now())
                                .build())
                        .build()
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.role").value("COMPANY"))
                .andExpect(jsonPath("$.data.user.institution").doesNotExist());
    }

    @Test
    void login_doesNotApplyInstitutionalRegistrationDomainRules() throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail("legacy@college.edu");
        req.setPassword("StrongPass@123");
        req.setExpectedRole(UserRole.STUDENT);

        when(authService.login(any(LoginRequest.class))).thenReturn(
                AuthResponse.builder()
                        .accessToken("access-jwt")
                        .refreshToken("refresh-jwt")
                        .tokenType("Bearer")
                        .expiresIn(900)
                        .user(UserSummaryResponse.builder()
                                .id(99L)
                                .fullName("Legacy Student")
                                .email("legacy@college.edu")
                                .role(UserRole.STUDENT)
                                .institution(null)
                                .enabled(true)
                                .createdAt(LocalDateTime.now())
                                .build())
                        .build()
        );

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("legacy@college.edu"));
    }
}
