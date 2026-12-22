package com.placement.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.*;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.AuthRateLimiterService;
import com.placement.auth.service.AuthService;
import com.placement.auth.service.GoogleOAuthService;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.TokenRefreshException;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.security.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@WebMvcTest(controllers = {AuthController.class, HealthController.class})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class AuthControllerWebMvcTest {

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
    void healthEndpoint_isPublic() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"));
    }

    @Test
    void meEndpoint_returnsJson401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void meEndpoint_returns200WithValidBearerJwt() throws Exception {
        User user = new User();
        user.setId(5L);
        user.setFullName("Student User");
        user.setEmail("student@college.edu");
        user.setPassword("hashed");
        user.setRole(UserRole.STUDENT);
        user.setBranch(com.placement.auth.entity.DepartmentBranch.IT);
        user.setEnabled(true);
        UserPrincipal principal = UserPrincipal.from(user);

        when(jwtService.extractUsername("valid-token")).thenReturn("student@college.edu");
        when(customUserDetailsService.loadUserByUsername("student@college.edu")).thenReturn(principal);
        when(jwtService.isTokenValid("valid-token", principal)).thenReturn(true);
        when(authService.getCurrentUser(5L)).thenReturn(UserSummaryResponse.from(user));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("student@college.edu"))
                .andExpect(jsonPath("$.data.role").value("STUDENT"))
                .andExpect(jsonPath("$.data.branch").value("IT"));
    }

    @Test
    void registerEndpoint_validatesRequestPayload() throws Exception {
        RegisterRequest invalid = new RegisterRequest();
        invalid.setFullName("");
        invalid.setEmail("not-an-email");
        invalid.setPassword("short");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.validationErrors.email").exists())
                .andExpect(jsonPath("$.validationErrors.password").exists())
                .andExpect(jsonPath("$.validationErrors.role").exists());
    }

    @Test
    void registerEndpoint_returns201VerificationRequiredForStudentWithoutTokens() throws Exception {
        RegisterRequest valid = new RegisterRequest();
        valid.setFullName("Aarav Mehta");
        valid.setEmail("aarav.cse27@jecrc.ac.in");
        valid.setPassword("StrongPass@123");
        valid.setRole(UserRole.STUDENT);

        AuthResponse authResponse = AuthResponse.builder()
                .verificationRequired(true)
                .verificationExpiresAt(java.time.Instant.parse("2026-12-18T12:05:00Z"))
                .user(UserSummaryResponse.builder()
                        .id(1L)
                        .fullName("Aarav Mehta")
                        .email("aarav.cse27@jecrc.ac.in")
                        .role(UserRole.STUDENT)
                        .institution(com.placement.auth.entity.Institution.JECRC_FOUNDATION)
                        .branch(com.placement.auth.entity.DepartmentBranch.CSE)
                        .enabled(true)
                        .emailVerified(false)
                        .build())
                .build();

        when(authService.register(any(RegisterRequest.class))).thenReturn(authResponse);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.verificationRequired").value(true))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.data.user.branch").value("CSE"))
                .andExpect(jsonPath("$.data.user.emailVerified").value(false));
    }

    @Test
    void verifyEmailAndResendOtpEndpoints_validatePayloadsAndSurfaceRateOrSmtpStatuses() throws Exception {
        com.placement.auth.dto.VerifyEmailRequest badOtp = new com.placement.auth.dto.VerifyEmailRequest();
        badOtp.setEmail("aarav.cse27@jecrc.ac.in");
        badOtp.setOtp("12ab");

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badOtp)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.otp").exists());

        com.placement.auth.dto.VerifyEmailRequest validOtp = new com.placement.auth.dto.VerifyEmailRequest();
        validOtp.setEmail("aarav.cse27@jecrc.ac.in");
        validOtp.setOtp("004219");

        when(authService.verifyEmail(any(com.placement.auth.dto.VerifyEmailRequest.class)))
                .thenReturn(com.placement.auth.dto.EmailVerificationResponse.builder()
                        .verified(true)
                        .email("aarav.cse27@jecrc.ac.in")
                        .institution(com.placement.auth.entity.Institution.JECRC_FOUNDATION)
                        .build());

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validOtp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true))
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"));

        com.placement.auth.dto.ResendOtpRequest resendReq = new com.placement.auth.dto.ResendOtpRequest();
        resendReq.setEmail("aarav.cse27@jecrc.ac.in");

        when(authService.resendOtp(any(com.placement.auth.dto.ResendOtpRequest.class)))
                .thenThrow(new com.placement.common.exception.TooManyRequestsException("Please wait 45 seconds"));

        mockMvc.perform(post("/api/v1/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resendReq)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));

        when(authService.resendOtp(any(com.placement.auth.dto.ResendOtpRequest.class)))
                .thenThrow(new com.placement.common.exception.OtpDeliveryException("SMTP down"));

        mockMvc.perform(post("/api/v1/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resendReq)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void login_returnsConsistentUnauthorizedResponseForDisabledAccountAndInvalidCredentials() throws Exception {
        com.placement.auth.dto.LoginRequest req = new com.placement.auth.dto.LoginRequest();
        req.setEmail("student.it27@jecrc.ac.in");
        req.setPassword("WrongPass123!");
        String payload = objectMapper.writeValueAsString(req);

        when(authService.login(any(com.placement.auth.dto.LoginRequest.class)))
                .thenThrow(new org.springframework.security.authentication.BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        when(authService.login(any(com.placement.auth.dto.LoginRequest.class)))
                .thenThrow(new org.springframework.security.authentication.DisabledException("User is disabled"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void registerEndpoint_returns403WhenAdminRoleAttempted() throws Exception {
        RegisterRequest adminRequest = new RegisterRequest();
        adminRequest.setFullName("Blocked Admin");
        adminRequest.setEmail("admin@college.edu");
        adminRequest.setPassword("StrongPass@123");
        adminRequest.setRole(UserRole.SUPER_ADMIN);

        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new ForbiddenOperationException("Self-registration is restricted to STUDENT and COMPANY accounts"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminRequest)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void refreshEndpoint_returns401WhenRefreshTokenInvalid() throws Exception {
        RefreshTokenRequest refreshRequest = new RefreshTokenRequest();
        refreshRequest.setRefreshToken("bad-refresh-token");

        when(authService.refreshToken(any(RefreshTokenRequest.class)))
                .thenThrow(new TokenRefreshException("Invalid refresh token"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshRequest)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void loginAndLogoutEndpoints_succeedWithValidPayloads() throws Exception {
        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setEmail("student@college.edu");
        loginRequest.setPassword("StrongPass@123");

        AuthResponse authResponse = AuthResponse.builder()
                .accessToken("jwt-token")
                .refreshToken("refresh-token")
                .tokenType("Bearer")
                .expiresIn(900_000L)
                .user(UserSummaryResponse.builder()
                        .id(5L)
                        .fullName("Student User")
                        .email("student@college.edu")
                        .role(UserRole.STUDENT)
                        .enabled(true)
                        .build())
                .build();

        when(authService.login(any(LoginRequest.class))).thenReturn(authResponse);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("jwt-token"));

        LogoutRequest logoutRequest = new LogoutRequest();
        logoutRequest.setRefreshToken("refresh-token");

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logoutRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void loginEndpoint_passesExpectedRoleAndReturns403WhenPortalMismatched() throws Exception {
        LoginRequest mismatched = new LoginRequest();
        mismatched.setEmail("student@college.edu");
        mismatched.setPassword("StrongPass@123");
        mismatched.setExpectedPortal(LoginPortal.ADMIN);

        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new ForbiddenOperationException("Access denied: your account is not authorized for this login portal."));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mismatched)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Access denied: your account is not authorized for this login portal."));
    }

    @Test
    void corsPreflight_allowsReactDevOrigins5173And5174() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));

        mockMvc.perform(options("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5174")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5174"));
    }

    @Test
    void logoutAllEndpoint_requiresAuthenticationRevokesTokensAndPropagatesServiceFailure() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout-all"))
                .andExpect(status().isUnauthorized());

        User user = new User();
        user.setId(77L);
        user.setFullName("Student Session");
        user.setEmail("session@jecrc.ac.in");
        user.setPassword("hashed");
        user.setRole(UserRole.STUDENT);
        user.setEnabled(true);
        UserPrincipal principal = UserPrincipal.from(user);

        when(jwtService.extractUsername("valid-token")).thenReturn("session@jecrc.ac.in");
        when(customUserDetailsService.loadUserByUsername("session@jecrc.ac.in")).thenReturn(principal);
        when(jwtService.isTokenValid("valid-token", principal)).thenReturn(true);

        mockMvc.perform(post("/api/v1/auth/logout-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(authService).logoutAll(77L);

        doThrow(new RuntimeException("Token store unavailable")).when(authService).logoutAll(77L);
        mockMvc.perform(post("/api/v1/auth/logout-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isInternalServerError());
    }
}
