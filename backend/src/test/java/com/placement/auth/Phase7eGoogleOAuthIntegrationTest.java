package com.placement.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.OAuthHandoffExchangeRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.OAuthHandoffCodeRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.auth.service.GoogleOAuthClient;
import com.placement.auth.service.GoogleOAuthService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.auth.google.enabled=true",
        "app.auth.google.client-id=test-client-id",
        "app.auth.google.client-secret=test-client-secret",
        "server.forward-headers-strategy=framework",
        "spring.datasource.url=jdbc:h2:mem:phase7e_oauth_it;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class Phase7eGoogleOAuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OAuthHandoffCodeRepository handoffCodeRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private GoogleOAuthClient googleOAuthClient;

    @BeforeEach
    void cleanDb() {
        handoffCodeRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void authorizeBehindHttpsReverseProxy_setsSecureHttpOnlySameSiteStateCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/auth/oauth2/google/authorize")
                        .param("portal", "STUDENT")
                        .header("X-Forwarded-Proto", "https"))
                .andExpect(status().isFound())
                .andReturn();

        List<String> setCookies = result.getResponse().getHeaders("Set-Cookie");
        assertThat(setCookies).anySatisfy(header -> {
            assertThat(header).contains(GoogleOAuthService.STATE_COOKIE_NAME + "=");
            assertThat(header).contains("HttpOnly");
            assertThat(header).contains("SameSite=Lax");
            assertThat(header).contains("Secure");
        });
    }

    @Test
    void fullOAuthFlow_provisionsEligibleCsaiStudent_andEnforcesAtomicSingleUseHandoff() throws Exception {
        AuthorizationContext ctx = initiate("STUDENT");
        when(googleOAuthClient.exchangeCodeForTokens(eq("g-code-1"), anyString()))
                .thenReturn(new GoogleOAuthClient.GoogleTokenResponse("id-tok-1"));
        when(googleOAuthClient.verifyIdToken("id-tok-1", ctx.nonce()))
                .thenReturn(new GoogleOAuthClient.GoogleIdTokenClaims(
                        "sub-csai-1", "rohan.csai23@jecrc.ac.in", true, "Rohan Verma"
                ));

        MvcResult callbackRes = mockMvc.perform(get("/api/v1/auth/oauth2/google/callback")
                        .param("code", "g-code-1")
                        .param("state", ctx.state())
                        .cookie(ctx.cookie()))
                .andExpect(status().isFound())
                .andReturn();

        String location = callbackRes.getResponse().getHeader("Location");
        assertThat(location).contains("#code=");
        String handoffCode = location.substring(location.indexOf("#code=") + 6);

        User created = userRepository.findByEmail("rohan.csai23@jecrc.ac.in").orElseThrow();
        assertThat(created.getRole()).isEqualTo(UserRole.STUDENT);
        assertThat(created.getBranch()).isEqualTo(DepartmentBranch.CSAI);
        assertThat(created.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(created.getGoogleSubjectId()).isEqualTo("sub-csai-1");
        assertThat(created.isEmailVerified()).isTrue();
        assertThat(created.getPassword()).isNotBlank();

        // Concurrent handoff exchange: only 1 thread succeeds, other gets 401
        OAuthHandoffExchangeRequest exchangeReq = new OAuthHandoffExchangeRequest();
        exchangeReq.setCode(handoffCode);
        String body = objectMapper.writeValueAsString(exchangeReq);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<Integer> task = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(post("/api/v1/auth/oauth2/exchange")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };
        List<Future<Integer>> futures = new ArrayList<>();
        futures.add(pool.submit(task));
        futures.add(pool.submit(task));
        ready.await();
        start.countDown();

        int s1 = futures.get(0).get();
        int s2 = futures.get(1).get();
        pool.shutdown();

        assertThat(List.of(s1, s2)).containsExactlyInAnyOrder(200, 401);

        // Replay also fails with 401
        mockMvc.perform(post("/api/v1/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void institutionalAndAccountLinkingRules_areStrictlyEnforced() throws Exception {
        // 1. Non-institutional Gmail rejected
        AuthorizationContext gmailCtx = initiate("STUDENT");
        when(googleOAuthClient.exchangeCodeForTokens(eq("code-gmail"), anyString()))
                .thenReturn(new GoogleOAuthClient.GoogleTokenResponse("id-gmail"));
        when(googleOAuthClient.verifyIdToken("id-gmail", gmailCtx.nonce()))
                .thenReturn(new GoogleOAuthClient.GoogleIdTokenClaims("sub-gmail", "user@gmail.com", true, "Gmail User"));

        MvcResult gmailRes = mockMvc.perform(get("/api/v1/auth/oauth2/google/callback")
                        .param("code", "code-gmail").param("state", gmailCtx.state()).cookie(gmailCtx.cookie()))
                .andExpect(status().isFound()).andReturn();
        assertThat(gmailRes.getResponse().getHeader("Location")).contains("#error=institutional_or_token_rejected");
        assertThat(userRepository.findByEmail("user@gmail.com")).isEmpty();

        // 2. Legacy AI branch rejected
        AuthorizationContext aiCtx = initiate("STUDENT");
        when(googleOAuthClient.exchangeCodeForTokens(eq("code-ai"), anyString()))
                .thenReturn(new GoogleOAuthClient.GoogleTokenResponse("id-ai"));
        when(googleOAuthClient.verifyIdToken("id-ai", aiCtx.nonce()))
                .thenReturn(new GoogleOAuthClient.GoogleIdTokenClaims("sub-ai", "asha.ai23@jecrc.ac.in", true, "Asha"));

        MvcResult aiRes = mockMvc.perform(get("/api/v1/auth/oauth2/google/callback")
                        .param("code", "code-ai").param("state", aiCtx.state()).cookie(aiCtx.cookie()))
                .andExpect(status().isFound()).andReturn();
        assertThat(aiRes.getResponse().getHeader("Location")).contains("#error=institutional_or_token_rejected");

        // 3. Unverified existing student cannot be auto-linked
        User unverified = saveStudent("unverified.cse23@jecrc.ac.in", null, true, false);
        AuthorizationContext unvCtx = initiate("STUDENT");
        when(googleOAuthClient.exchangeCodeForTokens(eq("code-unv"), anyString()))
                .thenReturn(new GoogleOAuthClient.GoogleTokenResponse("id-unv"));
        when(googleOAuthClient.verifyIdToken("id-unv", unvCtx.nonce()))
                .thenReturn(new GoogleOAuthClient.GoogleIdTokenClaims(
                        "sub-unv", "unverified.cse23@jecrc.ac.in", true, "Unverified"
                ));

        MvcResult unvRes = mockMvc.perform(get("/api/v1/auth/oauth2/google/callback")
                        .param("code", "code-unv").param("state", unvCtx.state()).cookie(unvCtx.cookie()))
                .andExpect(status().isFound()).andReturn();
        assertThat(unvRes.getResponse().getHeader("Location")).contains("#error=portal_or_account_forbidden");
        assertThat(userRepository.findById(unverified.getId()).orElseThrow().getGoogleSubjectId()).isNull();

        // 4. Verified existing student links once, and conflicting Google sub is rejected
        User verified = saveStudent("verified.it23@jecrc.ac.in", null, true, true);
        AuthorizationContext verCtx = initiate("STUDENT");
        when(googleOAuthClient.exchangeCodeForTokens(eq("code-ver"), anyString()))
                .thenReturn(new GoogleOAuthClient.GoogleTokenResponse("id-ver"));
        when(googleOAuthClient.verifyIdToken("id-ver", verCtx.nonce()))
                .thenReturn(new GoogleOAuthClient.GoogleIdTokenClaims(
                        "sub-ver-1", "verified.it23@jecrc.ac.in", true, "Verified"
                ));

        MvcResult verRes = mockMvc.perform(get("/api/v1/auth/oauth2/google/callback")
                        .param("code", "code-ver").param("state", verCtx.state()).cookie(verCtx.cookie()))
                .andExpect(status().isFound()).andReturn();
        assertThat(verRes.getResponse().getHeader("Location")).contains("#code=");
        assertThat(userRepository.findById(verified.getId()).orElseThrow().getGoogleSubjectId()).isEqualTo("sub-ver-1");

        AuthorizationContext conflictCtx = initiate("STUDENT");
        when(googleOAuthClient.exchangeCodeForTokens(eq("code-conf"), anyString()))
                .thenReturn(new GoogleOAuthClient.GoogleTokenResponse("id-conf"));
        when(googleOAuthClient.verifyIdToken("id-conf", conflictCtx.nonce()))
                .thenReturn(new GoogleOAuthClient.GoogleIdTokenClaims(
                        "sub-ver-DIFFERENT", "verified.it23@jecrc.ac.in", true, "Verified"
                ));
        MvcResult confRes = mockMvc.perform(get("/api/v1/auth/oauth2/google/callback")
                        .param("code", "code-conf").param("state", conflictCtx.state()).cookie(conflictCtx.cookie()))
                .andExpect(status().isFound()).andReturn();
        assertThat(confRes.getResponse().getHeader("Location")).contains("#error=account_link_conflict");

        // 5. ADMIN and COMPANY never auto-provision
        AuthorizationContext adminCtx = initiate("ADMIN");
        when(googleOAuthClient.exchangeCodeForTokens(eq("code-adm"), anyString()))
                .thenReturn(new GoogleOAuthClient.GoogleTokenResponse("id-adm"));
        when(googleOAuthClient.verifyIdToken("id-adm", adminCtx.nonce()))
                .thenReturn(new GoogleOAuthClient.GoogleIdTokenClaims(
                        "sub-adm", "newadmin@jecrc.ac.in", true, "New Admin"
                ));
        MvcResult admRes = mockMvc.perform(get("/api/v1/auth/oauth2/google/callback")
                        .param("code", "code-adm").param("state", adminCtx.state()).cookie(adminCtx.cookie()))
                .andExpect(status().isFound()).andReturn();
        assertThat(admRes.getResponse().getHeader("Location")).contains("#error=portal_or_account_forbidden");
        assertThat(userRepository.findByEmail("newadmin@jecrc.ac.in")).isEmpty();
    }

    private AuthorizationContext initiate(String portal) throws Exception {
        MvcResult initRes = mockMvc.perform(get("/api/v1/auth/oauth2/google/authorize")
                        .param("portal", portal))
                .andExpect(status().isFound())
                .andReturn();
        String location = initRes.getResponse().getHeader("Location");
        var params = UriComponentsBuilder.fromUriString(location).build().getQueryParams();
        Cookie stateCookie = initRes.getResponse().getCookie("pms_oauth_state");
        assertThat(stateCookie).isNotNull();
        return new AuthorizationContext(params.getFirst("state"), params.getFirst("nonce"), stateCookie);
    }

    private User saveStudent(String email, String googleSubjectId, boolean enabled, boolean emailVerified) {
        User u = new User();
        u.setFullName("Student");
        u.setEmail(email);
        u.setGoogleSubjectId(googleSubjectId);
        u.setPassword(passwordEncoder.encode("StrongPass123!"));
        u.setRole(UserRole.STUDENT);
        u.setInstitution(Institution.JECRC_FOUNDATION);
        u.setBranch(DepartmentBranch.CSE);
        u.setEnabled(enabled);
        u.setEmailVerified(emailVerified);
        return userRepository.saveAndFlush(u);
    }

    private record AuthorizationContext(String state, String nonce, Cookie cookie) {
    }
}
