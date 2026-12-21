package com.placement.auth.controller;

import com.placement.auth.dto.*;
import com.placement.auth.service.AuthRateLimiterService;
import com.placement.auth.service.AuthService;
import com.placement.common.response.ApiResponse;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST endpoints for authentication, JWT refresh rotation, logout, and active user lookup.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Registration, login, token refresh, and session management")
public class AuthController {

    private final AuthService authService;
    private final AuthRateLimiterService authRateLimiterService;

    @PostMapping("/register")
    @Operation(summary = "Register a STUDENT or COMPANY account")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkRegister(httpRequest);
        AuthResponse response = authService.register(request);
        String message = response.isVerificationRequired()
                ? "Account created. Please verify your institutional email using the 6-digit OTP sent to your email."
                : "Account registered successfully";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(message, response));
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify a student account email address using a 6-digit OTP")
    public ResponseEntity<ApiResponse<EmailVerificationResponse>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request
    ) {
        EmailVerificationResponse response = authService.verifyEmail(request);
        return ResponseEntity.ok(ApiResponse.ok("Email verified successfully. You can now sign in.", response));
    }

    @PostMapping("/resend-otp")
    @Operation(summary = "Resend a verification OTP for a pending student account")
    public ResponseEntity<ApiResponse<ResendOtpResponse>> resendOtp(
            @Valid @RequestBody ResendOtpRequest request
    ) {
        ResendOtpResponse response = authService.resendOtp(request);
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "If an unverified student account exists for this email, a new verification code has been sent.",
                        response
                )
        );
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkLogin(httpRequest, request.getEmail());
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Login successful", response));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue a new JWT access token")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkRefresh(httpRequest);
        AuthResponse response = authService.refreshToken(request);
        return ResponseEntity.ok(ApiResponse.ok("Access token refreshed", response));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke a single refresh token")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request);
        return ResponseEntity.ok(ApiResponse.ok("Logged out successfully", null));
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Revoke all active refresh tokens for the authenticated user")
    public ResponseEntity<ApiResponse<Void>> logoutAll(@AuthenticationPrincipal UserPrincipal principal) {
        authService.logoutAll(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Logged out from all active sessions", null));
    }

    @GetMapping("/me")
    @Operation(summary = "Fetch current authenticated user details")
    public ResponseEntity<ApiResponse<UserSummaryResponse>> me(@AuthenticationPrincipal UserPrincipal principal) {
        UserSummaryResponse user = authService.getCurrentUser(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Authenticated user profile fetched", user));
    }
}
