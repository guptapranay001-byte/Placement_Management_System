package com.placement.auth.controller;

import com.placement.auth.dto.*;
import com.placement.auth.service.AuthRateLimiterService;
import com.placement.auth.service.AuthService;
import com.placement.auth.service.GoogleOAuthService;
import com.placement.common.response.ApiResponse;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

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
    private final GoogleOAuthService googleOAuthService;

    @PostMapping("/register")
    @SecurityRequirements
    @Operation(summary = "Register a STUDENT or COMPANY account")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Account registered successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or institutional email policy violation"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Self-registration is restricted to STUDENT and COMPANY accounts"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email already registered"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Registration rate limit exceeded"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "Verification email delivery failed")
    })
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkRegister(httpRequest);
        AuthResponse response = authService.register(request);
        String message = response.isVerificationRequired()
                ? "If this email is eligible for registration, a 6-digit verification OTP has been sent to your email."
                : "Account registered successfully";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(message, response));
    }

    @PostMapping("/verify-email")
    @SecurityRequirements
    @Operation(summary = "Verify a student account email address using a 6-digit OTP")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Email verified successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or invalid/expired OTP"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Maximum incorrect OTP verification attempts exceeded")
    })
    public ResponseEntity<ApiResponse<EmailVerificationResponse>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkVerifyEmail(httpRequest);
        EmailVerificationResponse response = authService.verifyEmail(request);
        return ResponseEntity.ok(ApiResponse.ok("Email verified successfully. You can now sign in.", response));
    }

    @PostMapping("/resend-otp")
    @SecurityRequirements
    @Operation(summary = "Resend a verification OTP for a pending student account")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "OTP resend processed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "OTP resend cooldown active or resend-window limit reached"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "Verification email delivery failed")
    })
    public ResponseEntity<ApiResponse<ResendOtpResponse>> resendOtp(
            @Valid @RequestBody ResendOtpRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkResendOtp(httpRequest);
        ResendOtpResponse response = authService.resendOtp(request);
        return ResponseEntity.ok(
                ApiResponse.ok(
                        "If an unverified student account exists for this email, a new verification code has been sent.",
                        response
                )
        );
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Authenticate with email and password")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Login successful"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid credentials"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Account disabled, unverified, or portal role mismatch"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Login rate limit exceeded")
    })
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkLogin(httpRequest, request.getEmail());
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Login successful", response));
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(summary = "Rotate refresh token and issue a new JWT access token")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Access token refreshed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid, expired, or revoked refresh token"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Account is disabled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "Token refresh rate limit exceeded")
    })
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkRefresh(httpRequest);
        AuthResponse response = authService.refreshToken(request);
        return ResponseEntity.ok(ApiResponse.ok("Access token refreshed", response));
    }

    @PostMapping("/logout")
    @SecurityRequirements
    @Operation(summary = "Revoke a single refresh token")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Logged out successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed")
    })
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request);
        return ResponseEntity.ok(ApiResponse.ok("Logged out successfully", null));
    }

    @PostMapping("/logout-all")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Revoke all active refresh tokens for the authenticated user")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Logged out from all active sessions"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    public ResponseEntity<ApiResponse<Void>> logoutAll(@AuthenticationPrincipal UserPrincipal principal) {
        authService.logoutAll(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Logged out from all active sessions", null));
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Fetch current authenticated user details")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Authenticated user profile fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Account is disabled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Authenticated user not found")
    })
    public ResponseEntity<ApiResponse<UserSummaryResponse>> me(@AuthenticationPrincipal UserPrincipal principal) {
        UserSummaryResponse user = authService.getCurrentUser(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Authenticated user profile fetched", user));
    }

    @GetMapping("/oauth2/google/authorize")
    @SecurityRequirements
    @Operation(summary = "Initiate Google OAuth 2.0 Authorization Code + PKCE S256 login")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "302", description = "Redirects to Google OAuth consent screen"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid portal parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Google OAuth authentication is disabled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "OAuth rate limit exceeded")
    })
    public ResponseEntity<Void> authorizeGoogleOAuth(
            @RequestParam(defaultValue = "STUDENT") LoginPortal portal,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        authRateLimiterService.checkGoogleOAuth(httpRequest);
        String redirectUrl = googleOAuthService.initiateAuthorization(portal, httpRequest, httpResponse);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, URI.create(redirectUrl).toString())
                .build();
    }

    @GetMapping("/oauth2/google/callback")
    @SecurityRequirements
    @Operation(summary = "Handle Google OAuth 2.0 callback and issue single-use handoff code")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "302", description = "Redirects to frontend callback with single-use handoff code or error fragment"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Google OAuth authentication is disabled"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "OAuth rate limit exceeded")
    })
    public ResponseEntity<Void> handleGoogleOAuthCallback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            @CookieValue(name = GoogleOAuthService.STATE_COOKIE_NAME, required = false) String stateCookie,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        authRateLimiterService.checkGoogleOAuth(httpRequest);
        String redirectUrl = googleOAuthService.handleCallback(
                code, state, error, stateCookie, httpRequest, httpResponse
        );
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, URI.create(redirectUrl).toString())
                .build();
    }

    @PostMapping("/oauth2/exchange")
    @SecurityRequirements
    @Operation(summary = "Exchange a single-use Google OAuth handoff code for PlaceTrack JWT tokens")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "OAuth login successful"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid, expired, or replayed OAuth handoff code"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Google OAuth disabled, account disabled, unverified, or portal mismatch"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "OAuth rate limit exceeded")
    })
    public ResponseEntity<ApiResponse<AuthResponse>> exchangeGoogleOAuthHandoff(
            @Valid @RequestBody OAuthHandoffExchangeRequest request,
            HttpServletRequest httpRequest
    ) {
        authRateLimiterService.checkGoogleOAuth(httpRequest);
        AuthResponse response = googleOAuthService.exchangeHandoffCode(request.getCode());
        return ResponseEntity.ok(ApiResponse.ok("Login successful", response));
    }
}
