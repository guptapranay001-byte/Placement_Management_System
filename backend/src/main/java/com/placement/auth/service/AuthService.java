package com.placement.auth.service;

import com.placement.auth.dto.*;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.exception.TokenRefreshException;
import com.placement.common.util.EmailNormalizer;
import com.placement.config.InstitutionalEmailProperties;
import com.placement.config.OtpProperties;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Handles user registration, credential login, JWT refresh rotation, and session logout.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String BEARER_TYPE = "Bearer";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final OtpService otpService;
    private final OtpProperties otpProperties;
    private final InstitutionalEmailProperties institutionalEmailProperties;
    private final Clock clock;

    public AuthResponse register(RegisterRequest request) {
        if (request.getRole() == null || !request.getRole().isSelfRegistrable()) {
            throw new ForbiddenOperationException("Self-registration is restricted to STUDENT and COMPANY accounts");
        }

        String normalizedEmail = EmailNormalizer.normalize(request.getEmail());
        boolean foundationEnabled = institutionalEmailProperties == null
                || institutionalEmailProperties.isFoundationEnabled();
        boolean universityEnabled = institutionalEmailProperties != null
                && institutionalEmailProperties.isUniversityEnabled();
        InstitutionalEmailPolicy.ResolvedIdentity identity = InstitutionalEmailPolicy.resolvePolicy(
                request.getRole(), normalizedEmail, foundationEnabled, universityEnabled
        );

        if (request.getRole() == UserRole.STUDENT && otpProperties.isVerificationRequired()) {
            OtpService.PendingRegistrationOutcome outcome = otpService.registerPendingStudentAndSendOtp(
                    request.getFullName(),
                    normalizedEmail,
                    passwordEncoder.encode(request.getPassword()),
                    identity.institution(),
                    identity.branch()
            );
            return AuthResponse.builder()
                    .verificationRequired(true)
                    .verificationExpiresAt(outcome.expiresAt())
                    .user(UserSummaryResponse.from(outcome.user()))
                    .build();
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        User user = new User();
        user.setFullName(request.getFullName().trim());
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(request.getRole());
        user.setInstitution(request.getRole() == UserRole.STUDENT ? identity.institution() : null);
        user.setBranch(request.getRole() == UserRole.STUDENT ? identity.branch() : null);
        user.setEnabled(true);
        user.setEmailVerified(true);
        if (request.getRole() == UserRole.STUDENT) {
            user.setEmailVerifiedAt(LocalDateTime.now(clock));
        }

        User savedUser = userRepository.save(user);
        return issueAuthTokens(savedUser);
    }

    public EmailVerificationResponse verifyEmail(VerifyEmailRequest request) {
        return otpService.verifyEmailOtp(request.getEmail(), request.getOtp());
    }

    public ResendOtpResponse resendOtp(ResendOtpRequest request) {
        return otpService.resendOtp(request.getEmail());
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = EmailNormalizer.normalize(request.getEmail());
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
        );

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));

        if (request.getExpectedPortal() != null && !request.getExpectedPortal().allows(user.getRole())) {
            throw new ForbiddenOperationException(
                    "Access denied: your account is not authorized for this login portal."
            );
        }

        if (request.getExpectedRole() != null && user.getRole() != request.getExpectedRole()) {
            throw new ForbiddenOperationException(
                    "Access denied: your account is not authorized for this login portal."
            );
        }

        if (otpProperties.isVerificationRequired()
                && user.getRole() == UserRole.STUDENT
                && !user.isEmailVerified()) {
            throw new ForbiddenOperationException(
                    "Email verification required: please verify your institutional email with the OTP before logging in."
            );
        }

        return issueAuthTokens(user);
    }

    @Transactional(noRollbackFor = TokenRefreshException.class)
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        RefreshTokenService.RotatedToken rotated = refreshTokenService.rotateToken(request.getRefreshToken());
        User user = rotated.user();
        UserPrincipal principal = UserPrincipal.from(user);
        String accessToken = jwtService.generateAccessToken(principal);

        return buildAuthResponse(accessToken, rotated.refreshToken(), user);
    }

    @Transactional
    public void logout(LogoutRequest request) {
        refreshTokenService.revokeToken(request.getRefreshToken());
    }

    @Transactional
    public void logoutAll(Long userId) {
        refreshTokenService.revokeAllUserTokens(userId);
    }

    @Transactional(readOnly = true)
    public UserSummaryResponse getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return UserSummaryResponse.from(user);
    }

    private AuthResponse issueAuthTokens(User user) {
        UserPrincipal principal = UserPrincipal.from(user);
        String accessToken = jwtService.generateAccessToken(principal);
        String refreshToken = refreshTokenService.issueToken(user);
        return buildAuthResponse(accessToken, refreshToken, user);
    }

    private AuthResponse buildAuthResponse(String accessToken, String refreshToken, User user) {
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType(BEARER_TYPE)
                .expiresIn(jwtService.getAccessTokenExpirationMs())
                .user(UserSummaryResponse.from(user))
                .build();
    }
}
