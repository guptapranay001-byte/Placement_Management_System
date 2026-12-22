package com.placement.auth.service;

import com.placement.auth.dto.LoginPortal;
import com.placement.auth.repository.OAuthHandoffCodeRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.config.GoogleOAuthProperties;
import com.placement.config.InstitutionalEmailProperties;
import com.placement.config.JwtProperties;
import com.placement.security.JwtService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(MockitoExtension.class)
class Phase7eGoogleOAuthUnitTest {

    private static final String CLIENT_ID = "test-google-client-id.apps.googleusercontent.com";
    private static final String KID = "google-test-kid-1";

    @Mock
    private UserRepository userRepository;
    @Mock
    private OAuthHandoffCodeRepository handoffCodeRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private RefreshTokenService refreshTokenService;

    private Clock fixedClock;
    private GoogleOAuthProperties oauthProperties;
    private KeyPair rsaKeyPair;
    private RestClient.Builder restClientBuilder;
    private MockRestServiceServer mockServer;
    private RestGoogleOAuthClient oauthClient;

    @BeforeEach
    void setUp() throws Exception {
        fixedClock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC);

        oauthProperties = new GoogleOAuthProperties();
        oauthProperties.setEnabled(true);
        oauthProperties.setClientId(CLIENT_ID);
        oauthProperties.setClientSecret("test-google-secret");
        oauthProperties.setJwkSetUri("https://www.googleapis.com/oauth2/v3/certs");

        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        rsaKeyPair = generator.generateKeyPair();

        restClientBuilder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        oauthClient = new RestGoogleOAuthClient(oauthProperties, fixedClock, restClientBuilder);
    }

    @Test
    void verifyIdToken_acceptsValidSignedToken_andRejectsTamperedOrInvalidClaims() throws Exception {
        RSAPublicKey publicKey = (RSAPublicKey) rsaKeyPair.getPublic();
        String n = Base64.getUrlEncoder().withoutPadding().encodeToString(publicKey.getModulus().toByteArray());
        String e = Base64.getUrlEncoder().withoutPadding().encodeToString(publicKey.getPublicExponent().toByteArray());
        String jwksJson = """
                {"keys":[{"kid":"%s","kty":"RSA","n":"%s","e":"%s"}]}
                """.formatted(KID, n, e);

        mockServer.expect(requestTo("https://www.googleapis.com/oauth2/v3/certs"))
                .andRespond(withSuccess(jwksJson, MediaType.APPLICATION_JSON));

        Instant now = fixedClock.instant();
        String validToken = Jwts.builder()
                .header().keyId(KID).and()
                .issuer("https://accounts.google.com")
                .subject("sub-123")
                .audience().add(CLIENT_ID).and()
                .issuedAt(Date.from(now.minusSeconds(10)))
                .expiration(Date.from(now.plusSeconds(300)))
                .claims(Map.of(
                        "nonce", "nonce-abc",
                        "email", "asha.cse23@jecrc.ac.in",
                        "email_verified", true,
                        "name", "Asha Sharma"
                ))
                .signWith(rsaKeyPair.getPrivate())
                .compact();

        GoogleOAuthClient.GoogleIdTokenClaims verified = oauthClient.verifyIdToken(validToken, "nonce-abc");
        assertThat(verified.subject()).isEqualTo("sub-123");
        assertThat(verified.email()).isEqualTo("asha.cse23@jecrc.ac.in");
        assertThat(verified.emailVerified()).isTrue();
        assertThat(verified.fullName()).isEqualTo("Asha Sharma");
        mockServer.verify();

        // Wrong nonce rejected
        assertThatThrownBy(() -> oauthClient.verifyIdToken(validToken, "wrong-nonce"))
                .isInstanceOf(BadRequestException.class);

        // Unverified email rejected
        String unverifiedEmailToken = Jwts.builder()
                .header().keyId(KID).and()
                .issuer("https://accounts.google.com")
                .subject("sub-123")
                .audience().add(CLIENT_ID).and()
                .expiration(Date.from(now.plusSeconds(300)))
                .claims(Map.of("nonce", "nonce-abc", "email", "asha.cse23@jecrc.ac.in", "email_verified", false))
                .signWith(rsaKeyPair.getPrivate())
                .compact();
        assertThatThrownBy(() -> oauthClient.verifyIdToken(unverifiedEmailToken, "nonce-abc"))
                .isInstanceOf(BadRequestException.class);

        // Wrong issuer rejected
        String wrongIssuerToken = Jwts.builder()
                .header().keyId(KID).and()
                .issuer("https://evil.example.com")
                .subject("sub-123")
                .audience().add(CLIENT_ID).and()
                .expiration(Date.from(now.plusSeconds(300)))
                .claims(Map.of("nonce", "nonce-abc", "email", "asha.cse23@jecrc.ac.in", "email_verified", true))
                .signWith(rsaKeyPair.getPrivate())
                .compact();
        assertThatThrownBy(() -> oauthClient.verifyIdToken(wrongIssuerToken, "nonce-abc"))
                .isInstanceOf(BadRequestException.class);

        // Wrong audience rejected
        String wrongAudToken = Jwts.builder()
                .header().keyId(KID).and()
                .issuer("https://accounts.google.com")
                .subject("sub-123")
                .audience().add("other-client-id").and()
                .expiration(Date.from(now.plusSeconds(300)))
                .claims(Map.of("nonce", "nonce-abc", "email", "asha.cse23@jecrc.ac.in", "email_verified", true))
                .signWith(rsaKeyPair.getPrivate())
                .compact();
        assertThatThrownBy(() -> oauthClient.verifyIdToken(wrongAudToken, "nonce-abc"))
                .isInstanceOf(BadRequestException.class);

        // Expired token rejected
        String expiredToken = Jwts.builder()
                .header().keyId(KID).and()
                .issuer("https://accounts.google.com")
                .subject("sub-123")
                .audience().add(CLIENT_ID).and()
                .expiration(Date.from(now.minusSeconds(120)))
                .claims(Map.of("nonce", "nonce-abc", "email", "asha.cse23@jecrc.ac.in", "email_verified", true))
                .signWith(rsaKeyPair.getPrivate())
                .compact();
        assertThatThrownBy(() -> oauthClient.verifyIdToken(expiredToken, "nonce-abc"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void googleOAuthService_rejectsWhenDisabled_andValidatesTamperedStateCookie() {
        JwtProperties jwtProps = new JwtProperties();
        jwtProps.setSecret("dGVzdC1vbmx5LWp3dC1zZWNyZXQta2V5LWZvci1wbGFjZW1lbnQtc3lzdGVtLTIwMjY=");

        GoogleOAuthProperties disabledProps = new GoogleOAuthProperties();
        disabledProps.setEnabled(false);

        GoogleOAuthService disabledService = new GoogleOAuthService(
                disabledProps,
                new InstitutionalEmailProperties(),
                jwtProps,
                oauthClient,
                userRepository,
                handoffCodeRepository,
                passwordEncoder,
                jwtService,
                refreshTokenService,
                fixedClock
        );

        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        assertThatThrownBy(() -> disabledService.initiateAuthorization(LoginPortal.STUDENT, req, res))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> disabledService.exchangeHandoffCode("abc"))
                .isInstanceOf(ForbiddenOperationException.class);

        GoogleOAuthService enabledService = new GoogleOAuthService(
                oauthProperties,
                new InstitutionalEmailProperties(),
                jwtProps,
                oauthClient,
                userRepository,
                handoffCodeRepository,
                passwordEncoder,
                jwtService,
                refreshTokenService,
                fixedClock
        );

        String authUrl = enabledService.initiateAuthorization(LoginPortal.STUDENT, req, res);
        assertThat(authUrl).contains("code_challenge_method=S256");
        assertThat(res.getHeader("Set-Cookie")).contains(GoogleOAuthService.STATE_COOKIE_NAME);

        String tamperedRedirect = enabledService.handleCallback(
                "auth-code", "state-1", null, "tampered.cookie.value.STUDENT.9999999999.badsig", req, res
        );
        assertThat(tamperedRedirect).contains("#error=invalid_oauth_state");
    }
}
