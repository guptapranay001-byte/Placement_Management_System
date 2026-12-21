package com.placement.security;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.config.JwtProperties;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = Base64.getEncoder()
            .encodeToString("unit-test-secret-key-for-placement-system-2026".getBytes());

    private JwtService jwtService;
    private UserPrincipal studentPrincipal;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        properties.setAccessTokenExpirationMs(60_000L);
        properties.setRefreshTokenExpirationMs(300_000L);
        jwtService = new JwtService(properties);

        User user = new User();
        user.setId(10L);
        user.setFullName("Ananya Sharma");
        user.setEmail("ananya@college.edu");
        user.setPassword("encoded-password");
        user.setRole(UserRole.STUDENT);
        user.setEnabled(true);
        studentPrincipal = UserPrincipal.from(user);
    }

    @Test
    void generateAndValidateToken_succeedsForActiveMatchingUser() {
        String token = jwtService.generateAccessToken(studentPrincipal);

        assertThat(jwtService.extractUsername(token)).isEqualTo("ananya@college.edu");
        assertThat(jwtService.isTokenValid(token, studentPrincipal)).isTrue();
    }

    @Test
    void isTokenValid_returnsFalseForDisabledUser() {
        String token = jwtService.generateAccessToken(studentPrincipal);

        User disabledUser = new User();
        disabledUser.setId(10L);
        disabledUser.setFullName("Ananya Sharma");
        disabledUser.setEmail("ananya@college.edu");
        disabledUser.setPassword("encoded-password");
        disabledUser.setRole(UserRole.STUDENT);
        disabledUser.setEnabled(false);

        assertThat(jwtService.isTokenValid(token, UserPrincipal.from(disabledUser))).isFalse();
    }

    @Test
    void tamperedToken_throwsSignatureException() {
        String token = jwtService.generateAccessToken(studentPrincipal);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> jwtService.extractUsername(tampered))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void expiredToken_throwsExpiredJwtException() {
        JwtProperties expiredProps = new JwtProperties();
        expiredProps.setSecret(TEST_SECRET);
        expiredProps.setAccessTokenExpirationMs(-1_000L);
        JwtService expiredJwtService = new JwtService(expiredProps);

        String token = expiredJwtService.generateAccessToken(studentPrincipal);

        assertThatThrownBy(() -> jwtService.extractUsername(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void isTokenValid_returnsFalseForUnverifiedStudent() {
        String token = jwtService.generateAccessToken(studentPrincipal);

        User unverifiedStudent = new User();
        unverifiedStudent.setId(10L);
        unverifiedStudent.setFullName("Ananya Sharma");
        unverifiedStudent.setEmail("ananya@college.edu");
        unverifiedStudent.setPassword("encoded-password");
        unverifiedStudent.setRole(UserRole.STUDENT);
        unverifiedStudent.setEnabled(true);
        unverifiedStudent.setEmailVerified(false);

        assertThat(jwtService.isTokenValid(token, UserPrincipal.from(unverifiedStudent))).isFalse();
    }

    @Test
    void isTokenValid_returnsFalseWhenTokenRoleClaimDoesNotMatchDatabaseRole() {
        User branchAdmin = new User();
        branchAdmin.setId(77L);
        branchAdmin.setFullName("Branch Admin");
        branchAdmin.setEmail("it.admin@jecrc.ac.in");
        branchAdmin.setPassword("encoded-password");
        branchAdmin.setRole(UserRole.BRANCH_ADMIN);
        branchAdmin.setBranch(com.placement.auth.entity.DepartmentBranch.IT);
        branchAdmin.setEnabled(true);
        branchAdmin.setEmailVerified(true);

        String branchToken = jwtService.generateAccessToken(UserPrincipal.from(branchAdmin));
        assertThat(jwtService.isTokenValid(branchToken, UserPrincipal.from(branchAdmin))).isTrue();

        User promotedToSuperAdmin = new User();
        promotedToSuperAdmin.setId(77L);
        promotedToSuperAdmin.setFullName("Branch Admin");
        promotedToSuperAdmin.setEmail("it.admin@jecrc.ac.in");
        promotedToSuperAdmin.setPassword("encoded-password");
        promotedToSuperAdmin.setRole(UserRole.SUPER_ADMIN);
        promotedToSuperAdmin.setEnabled(true);
        promotedToSuperAdmin.setEmailVerified(true);

        assertThat(jwtService.isTokenValid(branchToken, UserPrincipal.from(promotedToSuperAdmin))).isFalse();

        // Pre-cutover legacy token carrying "role": "ADMIN" signed by the same key must also be rejected
        javax.crypto.SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                io.jsonwebtoken.io.Decoders.BASE64.decode(TEST_SECRET)
        );
        String legacyAdminJwt = io.jsonwebtoken.Jwts.builder()
                .claims(java.util.Map.of("userId", 77L, "role", "ADMIN", "fullName", "Legacy Admin"))
                .subject("it.admin@jecrc.ac.in")
                .issuedAt(new java.util.Date())
                .expiration(new java.util.Date(System.currentTimeMillis() + 60_000L))
                .signWith(key)
                .compact();

        assertThat(jwtService.isTokenValid(legacyAdminJwt, UserPrincipal.from(promotedToSuperAdmin))).isFalse();
    }

    @Test
    void isTokenValid_rejectsMissingNullNonNumericAndMismatchedUserIdClaims() {
        javax.crypto.SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                io.jsonwebtoken.io.Decoders.BASE64.decode(TEST_SECRET)
        );
        java.util.Date now = new java.util.Date();
        java.util.Date exp = new java.util.Date(now.getTime() + 60_000L);

        String missingUserIdToken = io.jsonwebtoken.Jwts.builder()
                .claims(java.util.Map.of("role", "STUDENT", "fullName", "Ananya Sharma"))
                .subject("ananya@college.edu")
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();

        java.util.Map<String, Object> nullUserIdClaims = new java.util.HashMap<>();
        nullUserIdClaims.put("userId", null);
        nullUserIdClaims.put("role", "STUDENT");
        String nullUserIdToken = io.jsonwebtoken.Jwts.builder()
                .claims(nullUserIdClaims)
                .subject("ananya@college.edu")
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();

        String nonNumericUserIdToken = io.jsonwebtoken.Jwts.builder()
                .claims(java.util.Map.of("userId", "10", "role", "STUDENT"))
                .subject("ananya@college.edu")
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();

        String mismatchedUserIdToken = io.jsonwebtoken.Jwts.builder()
                .claims(java.util.Map.of("userId", 999L, "role", "STUDENT"))
                .subject("ananya@college.edu")
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();

        assertThat(jwtService.isTokenValid(missingUserIdToken, studentPrincipal)).isFalse();
        assertThat(jwtService.isTokenValid(nullUserIdToken, studentPrincipal)).isFalse();
        assertThat(jwtService.isTokenValid(nonNumericUserIdToken, studentPrincipal)).isFalse();
        assertThat(jwtService.isTokenValid(mismatchedUserIdToken, studentPrincipal)).isFalse();
    }
}
