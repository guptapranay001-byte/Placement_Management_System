package com.placement.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.AuthResponse;
import com.placement.auth.dto.EmailVerificationResponse;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RefreshTokenRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.ResendOtpRequest;
import com.placement.auth.dto.ResendOtpResponse;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.AuthRateLimiterService;
import com.placement.auth.service.AuthService;
import com.placement.auth.service.GoogleOAuthService;
import com.placement.config.AuthRateLimitProperties;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.auth.rate-limit.enabled=true",
        "app.auth.rate-limit.trust-forwarded-headers=false",
        "app.auth.rate-limit.login.max-attempts=10",
        "app.auth.rate-limit.login.window-seconds=60",
        "app.auth.rate-limit.login-ip.max-attempts=12",
        "app.auth.rate-limit.login-ip.window-seconds=60",
        "app.auth.rate-limit.register.max-attempts=5",
        "app.auth.rate-limit.register.window-seconds=60",
        "app.auth.rate-limit.verify-email.max-attempts=15",
        "app.auth.rate-limit.verify-email.window-seconds=60",
        "app.auth.rate-limit.resend-otp.max-attempts=5",
        "app.auth.rate-limit.resend-otp.window-seconds=60",
        "app.auth.rate-limit.refresh.max-attempts=30",
        "app.auth.rate-limit.refresh.window-seconds=60"
})
@WebMvcTest(controllers = AuthController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class,
        AuthRateLimiterService.class,
        AuthRateLimitWebMvcTest.RateLimitTestConfig.class
})
@EnableConfigurationProperties({CorsProperties.class, AuthRateLimitProperties.class})
class AuthRateLimitWebMvcTest {

    @TestConfiguration
    static class RateLimitTestConfig {
        @Bean
        Clock testRateLimitClock() {
            return Clock.fixed(Instant.parse("2026-12-21T10:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private GoogleOAuthService googleOAuthService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void login_consumesRateLimitOnFailedAttemptsAndReturns429WhenExceededEvenWithSpoofedHeader() throws Exception {
        when(authService.login(any())).thenThrow(new BadCredentialsException("Invalid email or password"));

        LoginRequest req = new LoginRequest();
        req.setEmail("target.it27@jecrc.ac.in");
        req.setPassword("WrongPass123!");
        String payload = objectMapper.writeValueAsString(req);

        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", "198.51.100." + i)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", "198.51.100.99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void register_returns429AfterFiveAttemptsFromSameIp() throws Exception {
        when(authService.register(any())).thenReturn(AuthResponse.builder().verificationRequired(true).build());

        RegisterRequest req = new RegisterRequest();
        req.setFullName("Student User");
        req.setEmail("new.it27@jecrc.ac.in");
        req.setPassword("StrongPass123!");
        req.setRole(UserRole.STUDENT);
        String payload = objectMapper.writeValueAsString(req);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .with(r -> {
                                r.setRemoteAddr("10.20.30.40");
                                return r;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(post("/api/v1/auth/register")
                        .with(r -> {
                            r.setRemoteAddr("10.20.30.40");
                            return r;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void refresh_returns429AfterThirtyAttemptsFromSameIp() throws Exception {
        when(authService.refreshToken(any())).thenReturn(AuthResponse.builder().accessToken("new-jwt").build());

        RefreshTokenRequest req = new RefreshTokenRequest();
        req.setRefreshToken("opaque-refresh-token");
        String payload = objectMapper.writeValueAsString(req);

        for (int i = 0; i < 30; i++) {
            mockMvc.perform(post("/api/v1/auth/refresh")
                            .with(r -> {
                                r.setRemoteAddr("10.20.30.50");
                                return r;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .with(r -> {
                            r.setRemoteAddr("10.20.30.50");
                            return r;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void login_rotatingEmailsFromSameIp_returns429AfterPerIpLimit() throws Exception {
        when(authService.login(any())).thenThrow(new BadCredentialsException("Invalid email or password"));

        for (int i = 0; i < 12; i++) {
            LoginRequest req = new LoginRequest();
            req.setEmail("user" + i + ".it27@jecrc.ac.in");
            req.setPassword("WrongPass123!");
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(r -> {
                                r.setRemoteAddr("10.20.30.60");
                                return r;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isUnauthorized());
        }

        LoginRequest blocked = new LoginRequest();
        blocked.setEmail("user999.it27@jecrc.ac.in");
        blocked.setPassword("WrongPass123!");
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(r -> {
                            r.setRemoteAddr("10.20.30.60");
                            return r;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blocked)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void verifyEmail_returns429AfterIpLimit() throws Exception {
        when(authService.verifyEmail(any())).thenReturn(EmailVerificationResponse.builder().verified(true).build());

        VerifyEmailRequest req = new VerifyEmailRequest();
        req.setEmail("student.it27@jecrc.ac.in");
        req.setOtp("123456");
        String payload = objectMapper.writeValueAsString(req);

        for (int i = 0; i < 15; i++) {
            mockMvc.perform(post("/api/v1/auth/verify-email")
                            .with(r -> {
                                r.setRemoteAddr("10.20.30.70");
                                return r;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .with(r -> {
                            r.setRemoteAddr("10.20.30.70");
                            return r;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void resendOtp_returns429AfterIpLimit() throws Exception {
        when(authService.resendOtp(any())).thenReturn(ResendOtpResponse.builder().sent(true).build());

        ResendOtpRequest req = new ResendOtpRequest();
        req.setEmail("student.it27@jecrc.ac.in");
        String payload = objectMapper.writeValueAsString(req);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/resend-otp")
                            .with(r -> {
                                r.setRemoteAddr("10.20.30.80");
                                return r;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/v1/auth/resend-otp")
                        .with(r -> {
                            r.setRemoteAddr("10.20.30.80");
                            return r;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }
}
