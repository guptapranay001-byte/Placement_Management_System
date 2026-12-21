package com.placement.security;

import com.placement.auth.entity.UserRole;
import com.placement.config.JwtProperties;
import com.placement.config.OtpProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Map;

/**
 * Generates and verifies HMAC-SHA256 JWT access tokens.
 */
@Service
public class JwtService {

    private final JwtProperties jwtProperties;
    private final OtpProperties otpProperties;
    private final SecretKey signingKey;

    public JwtService(JwtProperties jwtProperties) {
        this(jwtProperties, defaultRequiredOtpProperties());
    }

    @Autowired
    public JwtService(JwtProperties jwtProperties, OtpProperties otpProperties) {
        this.jwtProperties = jwtProperties;
        this.otpProperties = otpProperties != null ? otpProperties : defaultRequiredOtpProperties();
        byte[] keyBytes = Decoders.BASE64.decode(jwtProperties.getSecret());
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes for HS256");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    private static OtpProperties defaultRequiredOtpProperties() {
        OtpProperties props = new OtpProperties();
        props.setVerificationRequired(true);
        return props;
    }

    public String generateAccessToken(UserPrincipal principal) {
        Date issuedAt = new Date();
        Date expiresAt = new Date(issuedAt.getTime() + jwtProperties.getAccessTokenExpirationMs());

        return Jwts.builder()
                .claims(Map.of(
                        "userId", principal.getId(),
                        "role", principal.getRole().name(),
                        "fullName", principal.getFullName()
                ))
                .subject(principal.getUsername())
                .issuedAt(issuedAt)
                .expiration(expiresAt)
                .signWith(signingKey)
                .compact();
    }

    public String extractUsername(String token) {
        return extractAllClaims(token).getSubject();
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        Claims claims = extractAllClaims(token);
        String subject = claims.getSubject();
        Date expiration = claims.getExpiration();
        String roleClaim = claims.get("role", String.class);
        Object userIdClaim = claims.get("userId");

        boolean roleAndIdentityMatch = !(userDetails instanceof UserPrincipal principal)
                || (roleClaim != null
                && roleClaim.equals(principal.getRole().name())
                && userIdClaim instanceof Number num
                && num.longValue() == principal.getId());

        boolean verifiedIfStudent = !otpProperties.isVerificationRequired()
                || !(userDetails instanceof UserPrincipal principal)
                || principal.getRole() != UserRole.STUDENT
                || principal.isEmailVerified();

        return subject != null
                && subject.equals(userDetails.getUsername())
                && userDetails.isEnabled()
                && roleAndIdentityMatch
                && verifiedIfStudent
                && expiration != null
                && expiration.after(new Date());
    }

    public long getAccessTokenExpirationMs() {
        return jwtProperties.getAccessTokenExpirationMs();
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
