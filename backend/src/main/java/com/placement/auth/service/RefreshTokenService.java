package com.placement.auth.service;

import com.placement.auth.entity.RefreshToken;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.common.exception.TokenRefreshException;
import com.placement.common.util.TokenHashUtil;
import com.placement.config.JwtProperties;
import com.placement.config.OtpProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;

/**
 * Issues, validates, rotates, and revokes persisted refresh tokens.
 */
@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties jwtProperties;
    private final OtpProperties otpProperties;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, JwtProperties jwtProperties) {
        this(refreshTokenRepository, jwtProperties, defaultRequiredOtpProperties(), Clock.systemUTC());
    }

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            JwtProperties jwtProperties,
            OtpProperties otpProperties
    ) {
        this(refreshTokenRepository, jwtProperties, otpProperties, Clock.systemUTC());
    }

    @Autowired
    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            JwtProperties jwtProperties,
            OtpProperties otpProperties,
            Clock clock
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtProperties = jwtProperties;
        this.otpProperties = otpProperties != null ? otpProperties : defaultRequiredOtpProperties();
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    private static OtpProperties defaultRequiredOtpProperties() {
        OtpProperties props = new OtpProperties();
        props.setVerificationRequired(true);
        return props;
    }

    @Transactional
    public String issueToken(User user) {
        String rawToken = generateOpaqueToken();
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        refreshToken.setExpiryDate(Instant.now(clock).plusMillis(jwtProperties.getRefreshTokenExpirationMs()));
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);
        return rawToken;
    }

    /**
     * Validates a refresh token and rotates it atomically.
     * Reusing a revoked token revokes all active tokens for that user.
     */
    @Transactional(noRollbackFor = TokenRefreshException.class)
    public RotatedToken rotateToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new TokenRefreshException("Refresh token is required");
        }

        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(TokenHashUtil.sha256Hex(rawRefreshToken))
                .orElseThrow(() -> new TokenRefreshException("Invalid refresh token"));

        User user = existing.getUser();
        if (existing.isRevoked()) {
            refreshTokenRepository.revokeAllActiveTokensByUserId(user.getId());
            throw new TokenRefreshException("Refresh token has been revoked. Please login again.");
        }

        if (existing.getExpiryDate().isBefore(Instant.now(clock))) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new TokenRefreshException("Refresh token has expired. Please login again.");
        }

        if (!user.isEnabled()) {
            throw new TokenRefreshException("User account is disabled");
        }
        if (otpProperties.isVerificationRequired()
                && user.getRole() == UserRole.STUDENT
                && !user.isEmailVerified()) {
            throw new TokenRefreshException("Email address is not verified");
        }

        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        String newRawToken = issueToken(user);
        return new RotatedToken(user, newRawToken);
    }

    @Transactional
    public void revokeToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHashForUpdate(TokenHashUtil.sha256Hex(rawRefreshToken))
                .ifPresent(token -> {
                    if (!token.isRevoked()) {
                        token.setRevoked(true);
                        refreshTokenRepository.save(token);
                    }
                });
    }

    @Transactional
    public void revokeAllUserTokens(Long userId) {
        refreshTokenRepository.revokeAllActiveTokensByUserId(userId);
    }

    @Transactional
    public int purgeExpiredTokens() {
        return refreshTokenRepository.deleteAllExpiredBefore(Instant.now(clock));
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record RotatedToken(User user, String refreshToken) {
    }
}
