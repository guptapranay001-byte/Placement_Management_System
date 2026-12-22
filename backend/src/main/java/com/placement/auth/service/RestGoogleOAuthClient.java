package com.placement.auth.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.placement.common.exception.BadRequestException;
import com.placement.config.GoogleOAuthProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Clock;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Default Google OAuth client using RestClient and JJWT 0.12.x JWKS RS256 verification.
 */
@Component
@Slf4j
public class RestGoogleOAuthClient implements GoogleOAuthClient {

    private static final Set<String> ALLOWED_ISSUERS = Set.of(
            "https://accounts.google.com",
            "accounts.google.com"
    );

    private final GoogleOAuthProperties properties;
    private final Clock clock;
    private final RestClient restClient;
    private final Map<String, PublicKey> jwkCache = new ConcurrentHashMap<>();

    public RestGoogleOAuthClient(
            GoogleOAuthProperties properties,
            Clock clock,
            RestClient.Builder restClientBuilder
    ) {
        this.properties = properties;
        this.clock = clock;
        this.restClient = restClientBuilder.build();
    }

    @Override
    public GoogleTokenResponse exchangeCodeForTokens(String code, String codeVerifier) {
        if (!StringUtils.hasText(properties.getClientId()) || !StringUtils.hasText(properties.getClientSecret())) {
            throw new IllegalStateException("Google OAuth client credentials are not configured");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("redirect_uri", properties.getRedirectUri());
        form.add("code_verifier", codeVerifier);
        form.add("grant_type", "authorization_code");

        GoogleTokenPayload payload = restClient.post()
                .uri(properties.getTokenUri())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(GoogleTokenPayload.class);

        if (payload == null || !StringUtils.hasText(payload.idToken())) {
            throw new BadRequestException("Google token exchange did not return a valid ID token");
        }
        return new GoogleTokenResponse(payload.idToken());
    }

    @Override
    public GoogleIdTokenClaims verifyIdToken(String idToken, String expectedNonce) {
        if (!StringUtils.hasText(idToken)) {
            throw new BadRequestException("Google ID token is missing");
        }
        if (!StringUtils.hasText(properties.getClientId())) {
            throw new IllegalStateException("Google OAuth client ID is not configured");
        }

        try {
            Jws<Claims> parsed = Jwts.parser()
                    .keyLocator(header -> resolvePublicKey(
                            header instanceof JwsHeader jwsHeader ? jwsHeader.getKeyId() : null))
                    .requireAudience(properties.getClientId())
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(idToken);

            Claims claims = parsed.getPayload();
            if (!ALLOWED_ISSUERS.contains(claims.getIssuer())) {
                throw new BadRequestException("Invalid Google ID token issuer");
            }

            String nonce = claims.get("nonce", String.class);
            if (!StringUtils.hasText(expectedNonce)
                    || !StringUtils.hasText(nonce)
                    || !MessageDigest.isEqual(
                    expectedNonce.getBytes(StandardCharsets.UTF_8),
                    nonce.getBytes(StandardCharsets.UTF_8))) {
                throw new BadRequestException("Invalid Google ID token nonce");
            }

            Boolean emailVerified = claims.get("email_verified", Boolean.class);
            if (!Boolean.TRUE.equals(emailVerified)) {
                throw new BadRequestException("Google account email is not verified");
            }

            String subject = claims.getSubject();
            String email = claims.get("email", String.class);
            if (!StringUtils.hasText(subject) || !StringUtils.hasText(email)) {
                throw new BadRequestException("Google ID token is missing required identity claims");
            }

            String fullName = claims.get("name", String.class);
            if (!StringUtils.hasText(fullName)) {
                fullName = email;
            }
            return new GoogleIdTokenClaims(subject, email, true, fullName.trim());
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Google ID token verification failed: {}", ex.getMessage());
            throw new BadRequestException("Invalid or expired Google ID token");
        }
    }

    private Key resolvePublicKey(String keyId) {
        if (!StringUtils.hasText(keyId)) {
            throw new BadRequestException("Google ID token is missing key identifier");
        }
        PublicKey cached = jwkCache.get(keyId);
        if (cached != null) {
            return cached;
        }
        refreshJwks();
        PublicKey refreshed = jwkCache.get(keyId);
        if (refreshed == null) {
            throw new BadRequestException("Unknown Google ID token signing key");
        }
        return refreshed;
    }

    private synchronized void refreshJwks() {
        GoogleJwkSetResponse jwkSet = restClient.get()
                .uri(properties.getJwkSetUri())
                .retrieve()
                .body(GoogleJwkSetResponse.class);
        if (jwkSet == null || jwkSet.keys() == null || jwkSet.keys().isEmpty()) {
            throw new IllegalStateException("Failed to retrieve Google JWKS public keys");
        }
        Map<String, PublicKey> updated = new ConcurrentHashMap<>();
        for (GoogleJwkKey key : jwkSet.keys()) {
            if ("RSA".equals(key.kty()) && StringUtils.hasText(key.kid())
                    && StringUtils.hasText(key.n()) && StringUtils.hasText(key.e())) {
                updated.put(key.kid(), buildRsaPublicKey(key.n(), key.e()));
            }
        }
        jwkCache.clear();
        jwkCache.putAll(updated);
    }

    private static PublicKey buildRsaPublicKey(String modulusBase64Url, String exponentBase64Url) {
        try {
            byte[] nBytes = Base64.getUrlDecoder().decode(modulusBase64Url);
            byte[] eBytes = Base64.getUrlDecoder().decode(exponentBase64Url);
            BigInteger modulus = new BigInteger(1, nBytes);
            BigInteger exponent = new BigInteger(1, eBytes);
            RSAPublicKeySpec spec = new RSAPublicKeySpec(modulus, exponent);
            return KeyFactory.getInstance("RSA").generatePublic(spec);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse Google RSA public key", ex);
        }
    }

    private record GoogleTokenPayload(@JsonProperty("id_token") String idToken) {
    }

    private record GoogleJwkSetResponse(List<GoogleJwkKey> keys) {
    }

    private record GoogleJwkKey(String kid, String kty, String n, String e) {
    }
}
