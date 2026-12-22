package com.placement.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.LogoutRequest;
import com.placement.auth.dto.RefreshTokenRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.RefreshToken;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.auth.service.RefreshTokenService;
import com.placement.common.util.TokenHashUtil;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RefreshTokenConcurrencyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private RefreshTokenService refreshTokenService;
    @Autowired
    private JwtService jwtService;

    @AfterEach
    void cleanup() {
        refreshTokenRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void concurrentRefresh_twoThreadsWithSameToken_onlyOneRotatesAndReuseRevokesReplacement() throws Exception {
        User user = createVerifiedStudent("concurrent.refresh.it27@jecrc.ac.in");
        String rawToken = refreshTokenService.issueToken(user);

        RefreshTokenRequest request = new RefreshTokenRequest();
        request.setRefreshToken(rawToken);
        String body = objectMapper.writeValueAsString(request);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<MvcResult> f1 = executor.submit(() -> executeRefreshBehindBarrier(body, ready, start));
            Future<MvcResult> f2 = executor.submit(() -> executeRefreshBehindBarrier(body, ready, start));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            MvcResult r1 = f1.get(10, TimeUnit.SECONDS);
            MvcResult r2 = f2.get(10, TimeUnit.SECONDS);

            List<Integer> statuses = List.of(r1.getResponse().getStatus(), r2.getResponse().getStatus());
            assertThat(statuses).containsExactlyInAnyOrder(200, 401);

            MvcResult winnerResult = r1.getResponse().getStatus() == 200 ? r1 : r2;
            MvcResult loserResult = r1.getResponse().getStatus() == 401 ? r1 : r2;

            JsonNode winnerJson = objectMapper.readTree(winnerResult.getResponse().getContentAsString());
            String winningReplacementToken = winnerJson.path("data").path("refreshToken").asText();
            assertThat(winningReplacementToken).isNotBlank().isNotEqualTo(rawToken);

            assertThat(loserResult.getResponse().getContentAsString()).contains("revoked");

            // Losing thread must NOT create a second replacement token; only 2 rows exist (original + 1 replacement)
            List<RefreshToken> persisted = refreshTokenRepository.findAll().stream()
                    .filter(rt -> rt.getUser().getId().equals(user.getId()))
                    .toList();
            assertThat(persisted).hasSize(2);

            // Reuse detection committed by the losing thread revokes the winning replacement token too
            assertThat(persisted).allMatch(RefreshToken::isRevoked);

            RefreshTokenRequest replayWinner = new RefreshTokenRequest();
            replayWinner.setRefreshToken(winningReplacementToken);
            mockMvc.perform(post("/api/v1/auth/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(replayWinner)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Refresh token has been revoked. Please login again."));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentRefreshAndLogout_neverIssuesDuplicateActiveTokens() throws Exception {
        User user = createVerifiedStudent("concurrent.logout.it27@jecrc.ac.in");
        String rawToken = refreshTokenService.issueToken(user);

        RefreshTokenRequest refreshReq = new RefreshTokenRequest();
        refreshReq.setRefreshToken(rawToken);
        String refreshBody = objectMapper.writeValueAsString(refreshReq);

        LogoutRequest logoutReq = new LogoutRequest();
        logoutReq.setRefreshToken(rawToken);
        String logoutBody = objectMapper.writeValueAsString(logoutReq);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<MvcResult> refreshFuture = executor.submit(() -> executeRefreshBehindBarrier(refreshBody, ready, start));
            Future<MvcResult> logoutFuture = executor.submit(() -> executeLogoutBehindBarrier(logoutBody, ready, start));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            MvcResult refreshResult = refreshFuture.get(10, TimeUnit.SECONDS);
            MvcResult logoutResult = logoutFuture.get(10, TimeUnit.SECONDS);

            assertThat(logoutResult.getResponse().getStatus()).isEqualTo(200);
            int refreshStatus = refreshResult.getResponse().getStatus();
            assertThat(refreshStatus).isIn(200, 401);

            List<RefreshToken> persisted = refreshTokenRepository.findAll().stream()
                    .filter(rt -> rt.getUser().getId().equals(user.getId()))
                    .toList();
            long activeCount = persisted.stream().filter(rt -> !rt.isRevoked()).count();

            if (refreshStatus == 401) {
                // Logout acquired the lock first, so refresh saw revoked token and issued nothing
                assertThat(persisted).hasSize(1);
                assertThat(activeCount).isZero();
            } else {
                // Refresh acquired the lock first and rotated once; logout observed original already revoked
                assertThat(persisted).hasSize(2);
                assertThat(activeCount).isEqualTo(1);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void expiredAndRevokedTokensRemainRejected_andLogoutAndLogoutAllWork() throws Exception {
        User user = createVerifiedStudent("token.lifecycle.it27@jecrc.ac.in");

        // Expired token is rejected and marked revoked
        String expiredRaw = "expired-raw-token-value";
        RefreshToken expired = new RefreshToken();
        expired.setUser(user);
        expired.setTokenHash(TokenHashUtil.sha256Hex(expiredRaw));
        expired.setExpiryDate(Instant.now().minusSeconds(120));
        expired.setRevoked(false);
        refreshTokenRepository.saveAndFlush(expired);

        RefreshTokenRequest expiredReq = new RefreshTokenRequest();
        expiredReq.setRefreshToken(expiredRaw);
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(expiredReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Refresh token has expired. Please login again."));

        RefreshToken reloadedExpired = refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(expiredRaw))
                .orElseThrow();
        assertThat(reloadedExpired.isRevoked()).isTrue();

        // Two active sessions: single logout revokes one, reuse of revoked token revokes the second too
        String session1 = refreshTokenService.issueToken(user);
        String session2 = refreshTokenService.issueToken(user);

        LogoutRequest singleLogout = new LogoutRequest();
        singleLogout.setRefreshToken(session1);
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(singleLogout)))
                .andExpect(status().isOk());

        RefreshTokenRequest replaySession1 = new RefreshTokenRequest();
        replaySession1.setRefreshToken(session1);
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(replaySession1)))
                .andExpect(status().isUnauthorized());

        RefreshToken reloadedSession2 = refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(session2))
                .orElseThrow();
        assertThat(reloadedSession2.isRevoked()).isTrue();

        // Fresh session + logout-all revokes all active tokens
        String session3 = refreshTokenService.issueToken(user);
        String session4 = refreshTokenService.issueToken(user);
        String accessJwt = jwtService.generateAccessToken(UserPrincipal.from(user));

        mockMvc.perform(post("/api/v1/auth/logout-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessJwt))
                .andExpect(status().isOk());

        assertThat(refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(session3)).orElseThrow().isRevoked())
                .isTrue();
        assertThat(refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(session4)).orElseThrow().isRevoked())
                .isTrue();
    }

    private MvcResult executeRefreshBehindBarrier(
            String body,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        return mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult executeLogoutBehindBarrier(
            String body,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        return mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private User createVerifiedStudent(String email) {
        User user = new User();
        user.setFullName("Test Student");
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode("SecretPass123!"));
        user.setRole(UserRole.STUDENT);
        user.setInstitution(Institution.JECRC_FOUNDATION);
        user.setBranch(DepartmentBranch.IT);
        user.setEnabled(true);
        user.setEmailVerified(true);
        return userRepository.saveAndFlush(user);
    }
}
