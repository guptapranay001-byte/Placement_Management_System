package com.placement.auth.service;

import com.placement.auth.dto.AuthResponse;
import com.placement.auth.dto.LoginPortal;
import com.placement.auth.dto.UserSummaryResponse;
import com.placement.auth.entity.OAuthHandoffCode;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.OAuthHandoffCodeRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.TokenRefreshException;
import com.placement.common.util.EmailNormalizer;
import com.placement.config.GoogleOAuthProperties;
import com.placement.config.InstitutionalEmailProperties;
import com.placement.config.JwtProperties;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Coordinates Google OAuth 2.0 authorization code + PKCE S256 flow, strict institutional/account linking,
 * DB-backed single-use handoff code issuance, and PlaceTrack JWT/refresh-token exchange.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GoogleOAuthService {

    public static final String STATE_COOKIE_NAME = "pms_oauth_state";
    private static final String BEARER_TYPE = "Bearer";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final GoogleOAuthProperties googleOAuthProperties;
    private final InstitutionalEmailProperties institutionalEmailProperties;
    private final JwtProperties jwtProperties;
    private final GoogleOAuthClient googleOAuthClient;
    private final UserRepository userRepository;
    private final OAuthHandoffCodeRepository handoffCodeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final Clock clock;

    private final SecureRandom secureRandom = new SecureRandom();

    public String initiateAuthorization(
            LoginPortal portal,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        requireGoogleOAuthEnabled();
        if (!StringUtils.hasText(googleOAuthProperties.getClientId())) {
            throw new IllegalStateException("Google OAuth client ID is not configured");
        }
        LoginPortal targetPortal = portal != null ? portal : LoginPortal.STUDENT;

        String state = randomUrlSafeToken(32);
        String nonce = randomUrlSafeToken(32);
        String codeVerifier = randomUrlSafeToken(48);
        String codeChallenge = sha256Base64Url(codeVerifier);
        long expiresAtEpochSec = clock.instant().plusSeconds(googleOAuthProperties.getStateTtlSeconds()).getEpochSecond();

        String cookiePayload = state + "." + nonce + "." + codeVerifier + "." + targetPortal.name() + "." + expiresAtEpochSec;
        String signature = signStatePayload(cookiePayload);
        String signedCookie = cookiePayload + "." + signature;

        ResponseCookie cookie = ResponseCookie.from(STATE_COOKIE_NAME, signedCookie)
                .httpOnly(true)
                .secure(request.isSecure())
                .sameSite("Lax")
                .path("/api/v1/auth/oauth2/google")
                .maxAge(googleOAuthProperties.getStateTtlSeconds())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());

        return UriComponentsBuilder.fromUriString(googleOAuthProperties.getAuthorizationUri())
                .queryParam("client_id", googleOAuthProperties.getClientId())
                .queryParam("redirect_uri", googleOAuthProperties.getRedirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", "openid email profile")
                .queryParam("state", state)
                .queryParam("nonce", nonce)
                .queryParam("code_challenge", codeChallenge)
                .queryParam("code_challenge_method", "S256")
                .queryParam("prompt", "select_account")
                .build()
                .encode()
                .toUriString();
    }

    @Transactional
    public String handleCallback(
            String code,
            String state,
            String error,
            String stateCookieValue,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        clearStateCookie(request, response);
        requireGoogleOAuthEnabled();

        if (StringUtils.hasText(error)) {
            return buildFrontendErrorRedirect("google_auth_cancelled");
        }
        if (!StringUtils.hasText(code) || !StringUtils.hasText(state) || !StringUtils.hasText(stateCookieValue)) {
            return buildFrontendErrorRedirect("invalid_oauth_state");
        }

        StateEnvelope envelope;
        try {
            envelope = parseAndVerifyStateCookie(stateCookieValue, state);
        } catch (BadRequestException ex) {
            return buildFrontendErrorRedirect("invalid_oauth_state");
        }

        try {
            GoogleOAuthClient.GoogleTokenResponse tokens =
                    googleOAuthClient.exchangeCodeForTokens(code, envelope.codeVerifier());
            GoogleOAuthClient.GoogleIdTokenClaims claims =
                    googleOAuthClient.verifyIdToken(tokens.idToken(), envelope.nonce());

            User user = resolveOrProvisionUser(claims, envelope.portal());
            String rawHandoffCode = issueHandoffCode(user, envelope.portal());
            return googleOAuthProperties.getFrontendCallbackUrl() + "#code=" + urlEncode(rawHandoffCode);
        } catch (ForbiddenOperationException ex) {
            return buildFrontendErrorRedirect("portal_or_account_forbidden", ex.getMessage());
        } catch (DuplicateResourceException ex) {
            return buildFrontendErrorRedirect("account_link_conflict", ex.getMessage());
        } catch (BadRequestException ex) {
            return buildFrontendErrorRedirect("institutional_or_token_rejected", ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn("Unexpected Google OAuth callback failure: {}", ex.getMessage());
            return buildFrontendErrorRedirect("oauth_callback_failed");
        }
    }

    @Transactional(noRollbackFor = TokenRefreshException.class)
    public AuthResponse exchangeHandoffCode(String rawCode) {
        requireGoogleOAuthEnabled();
        if (!StringUtils.hasText(rawCode)) {
            throw new TokenRefreshException("OAuth handoff code is required");
        }

        String codeHash = sha256Hex(rawCode.trim());
        OAuthHandoffCode handoff = handoffCodeRepository.findByCodeHashForUpdate(codeHash)
                .orElseThrow(() -> new TokenRefreshException("Invalid or expired OAuth handoff code"));

        Instant now = clock.instant();
        if (handoff.isConsumed()) {
            throw new TokenRefreshException("OAuth handoff code has already been used");
        }
        if (handoff.isExpired(now)) {
            throw new TokenRefreshException("OAuth handoff code has expired");
        }

        handoff.setConsumedAt(now);
        handoffCodeRepository.saveAndFlush(handoff);

        User user = handoff.getUser();
        if (user == null || !user.isEnabled()) {
            throw new ForbiddenOperationException("Account is disabled");
        }
        if (!user.isEmailVerified()) {
            throw new ForbiddenOperationException(
                    "Email verification required: please verify your institutional email before signing in."
            );
        }
        if (!handoff.getExpectedPortal().allows(user.getRole())) {
            throw new ForbiddenOperationException(
                    "Access denied: your account is not authorized for this login portal."
            );
        }

        UserPrincipal principal = UserPrincipal.from(user);
        String accessToken = jwtService.generateAccessToken(principal);
        String refreshToken = refreshTokenService.issueToken(user);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType(BEARER_TYPE)
                .expiresIn(jwtService.getAccessTokenExpirationMs())
                .user(UserSummaryResponse.from(user))
                .build();
    }

    private User resolveOrProvisionUser(GoogleOAuthClient.GoogleIdTokenClaims claims, LoginPortal portal) {
        String normalizedEmail = EmailNormalizer.normalize(claims.email());
        if (!StringUtils.hasText(normalizedEmail)) {
            throw new BadRequestException("Google account did not provide a valid email address");
        }
        String subject = claims.subject().trim();

        Optional<User> bySubject = userRepository.findByGoogleSubjectIdForUpdate(subject);
        if (bySubject.isPresent()) {
            User existing = bySubject.get();
            validateExistingUserAccess(existing, portal);
            if (!normalizedEmail.equals(existing.getEmail())) {
                throw new DuplicateResourceException("Google account email does not match the linked PlaceTrack account");
            }
            return existing;
        }

        Optional<User> byEmail = userRepository.findByEmailForUpdate(normalizedEmail);
        if (byEmail.isPresent()) {
            User existing = byEmail.get();
            if (!existing.isEmailVerified()) {
                throw new ForbiddenOperationException(
                        "Email verification required: please complete PlaceTrack OTP verification before linking Google."
                );
            }
            validateExistingUserAccess(existing, portal);
            if (StringUtils.hasText(existing.getGoogleSubjectId()) && !subject.equals(existing.getGoogleSubjectId())) {
                throw new DuplicateResourceException(
                        "This email is already linked to a different Google account"
                );
            }
            existing.setGoogleSubjectId(subject);
            return userRepository.saveAndFlush(existing);
        }

        if (portal != LoginPortal.STUDENT) {
            throw new ForbiddenOperationException(
                    "Self-provisioning via Google is restricted to eligible student accounts."
            );
        }

        boolean foundationEnabled = institutionalEmailProperties == null
                || institutionalEmailProperties.isFoundationEnabled();
        boolean universityEnabled = institutionalEmailProperties != null
                && institutionalEmailProperties.isUniversityEnabled();
        InstitutionalEmailPolicy.ResolvedIdentity identity = InstitutionalEmailPolicy.resolvePolicy(
                UserRole.STUDENT, normalizedEmail, foundationEnabled, universityEnabled
        );

        User studentUser = new User();
        studentUser.setFullName(StringUtils.hasText(claims.fullName()) ? claims.fullName().trim() : normalizedEmail);
        studentUser.setEmail(normalizedEmail);
        studentUser.setGoogleSubjectId(subject);
        studentUser.setPassword(passwordEncoder.encode(randomUrlSafeToken(32)));
        studentUser.setRole(UserRole.STUDENT);
        studentUser.setInstitution(identity.institution());
        studentUser.setBranch(identity.branch());
        studentUser.setEnabled(true);
        studentUser.setEmailVerified(true);
        studentUser.setEmailVerifiedAt(LocalDateTime.now(clock));

        try {
            return userRepository.saveAndFlush(studentUser);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("An account conflict occurred while linking this Google identity");
        }
    }

    private void validateExistingUserAccess(User user, LoginPortal portal) {
        if (!user.isEnabled()) {
            throw new ForbiddenOperationException("Account is disabled");
        }
        if (!user.isEmailVerified()) {
            throw new ForbiddenOperationException(
                    "Email verification required: please verify your institutional email before signing in."
            );
        }
        if (!portal.allows(user.getRole())) {
            throw new ForbiddenOperationException(
                    "Access denied: your account is not authorized for this login portal."
            );
        }
    }

    private String issueHandoffCode(User user, LoginPortal portal) {
        String rawCode = randomUrlSafeToken(32);
        OAuthHandoffCode handoff = new OAuthHandoffCode();
        handoff.setCodeHash(sha256Hex(rawCode));
        handoff.setUser(user);
        handoff.setExpectedPortal(portal);
        Instant now = clock.instant();
        handoff.setCreatedAt(now);
        handoff.setExpiresAt(now.plusSeconds(googleOAuthProperties.getHandoffCodeTtlSeconds()));
        handoffCodeRepository.saveAndFlush(handoff);
        return rawCode;
    }

    private StateEnvelope parseAndVerifyStateCookie(String cookieValue, String returnedState) {
        String[] parts = cookieValue.split("\\.");
        if (parts.length != 6) {
            throw new BadRequestException("Malformed OAuth state cookie");
        }
        String state = parts[0];
        String nonce = parts[1];
        String codeVerifier = parts[2];
        String portalRaw = parts[3];
        String expiresAtRaw = parts[4];
        String signature = parts[5];

        String payload = state + "." + nonce + "." + codeVerifier + "." + portalRaw + "." + expiresAtRaw;
        String expectedSignature = signStatePayload(payload);
        if (!MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8))) {
            throw new BadRequestException("Invalid OAuth state signature");
        }
        if (!MessageDigest.isEqual(
                state.getBytes(StandardCharsets.UTF_8),
                returnedState.getBytes(StandardCharsets.UTF_8))) {
            throw new BadRequestException("OAuth state mismatch");
        }

        long expiresAtEpochSec;
        try {
            expiresAtEpochSec = Long.parseLong(expiresAtRaw);
        } catch (NumberFormatException ex) {
            throw new BadRequestException("Invalid OAuth state expiry");
        }
        if (clock.instant().getEpochSecond() > expiresAtEpochSec) {
            throw new BadRequestException("OAuth state expired");
        }

        LoginPortal portal;
        try {
            portal = LoginPortal.valueOf(portalRaw);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid OAuth portal");
        }
        return new StateEnvelope(state, nonce, codeVerifier, portal);
    }

    private void clearStateCookie(HttpServletRequest request, HttpServletResponse response) {
        ResponseCookie expired = ResponseCookie.from(STATE_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(request.isSecure())
                .sameSite("Lax")
                .path("/api/v1/auth/oauth2/google")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, expired.toString());
    }

    private void requireGoogleOAuthEnabled() {
        if (!googleOAuthProperties.isEnabled()) {
            throw new ForbiddenOperationException("Google OAuth authentication is currently disabled");
        }
    }

    private String signStatePayload(String payload) {
        try {
            byte[] secretBytes = jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8);
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to sign OAuth state", ex);
        }
    }

    private String randomUrlSafeToken(int byteLength) {
        byte[] bytes = new byte[byteLength];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Base64Url(String input) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private static String sha256Hex(String input) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private String buildFrontendErrorRedirect(String errorCode) {
        return googleOAuthProperties.getFrontendCallbackUrl() + "#error=" + urlEncode(errorCode);
    }

    private String buildFrontendErrorRedirect(String errorCode, String message) {
        return googleOAuthProperties.getFrontendCallbackUrl()
                + "#error=" + urlEncode(errorCode)
                + "&message=" + urlEncode(message);
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private record StateEnvelope(String state, String nonce, String codeVerifier, LoginPortal portal) {
    }
}
