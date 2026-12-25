package com.placement.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.LoginRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies embedded Tomcat RemoteIpValve behavior when requests arrive from a trusted proxy
 * (configured as loopback in this test-only context to simulate Nginx at 172.28.0.2).
 */
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.forward-headers-strategy=native",
                "server.tomcat.remoteip.remote-ip-header=X-Forwarded-For",
                "server.tomcat.remoteip.protocol-header=X-Forwarded-Proto",
                "server.tomcat.remoteip.protocol-header-https-value=https",
                "server.tomcat.remoteip.internal-proxies=127\\.0\\.0\\.1|0:0:0:0:0:0:0:1",
                "app.auth.rate-limit.enabled=true",
                "app.auth.rate-limit.trust-forwarded-headers=false",
                "app.auth.rate-limit.login.max-attempts=3",
                "app.auth.rate-limit.login.window-seconds=60",
                "app.auth.rate-limit.login-ip.max-attempts=3",
                "app.auth.rate-limit.login-ip.window-seconds=60",
                "app.auth.google.enabled=true",
                "app.auth.google.client-id=test-client-id",
                "app.auth.google.client-secret=test-client-secret",
                "spring.datasource.url=jdbc:h2:mem:remoteip_trusted_it;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
        }
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RemoteIpValveTrustedProxyIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Test
    void trustedProxy_forwardsClientIp_andIsolatesIndependentClientBuckets() throws Exception {
        String body = loginPayload("shared.it27@jecrc.ac.in");

        for (int i = 0; i < 3; i++) {
            assertThat(postLogin(body, "198.51.100.10").statusCode()).isEqualTo(401);
        }
        assertThat(postLogin(body, "198.51.100.10").statusCode()).isEqualTo(429);

        // Distinct validated client IP receives an independent rate-limit bucket
        assertThat(postLogin(body, "198.51.100.11").statusCode()).isEqualTo(401);
    }

    @Test
    void trustedProxy_ignoresSpoofedLeftmostIp_viaRightToLeftProcessing() throws Exception {
        String body = loginPayload("spoof.it27@jecrc.ac.in");

        for (int i = 1; i <= 3; i++) {
            String xff = "203.0.113." + i + ", 198.51.100.20";
            assertThat(postLogin(body, xff).statusCode()).isEqualTo(401);
        }
        assertThat(postLogin(body, "203.0.113.99, 198.51.100.20").statusCode()).isEqualTo(429);
    }

    @Test
    void trustedProxy_handlesMalformedForwardedHeadersSafely() throws Exception {
        String body = loginPayload("malformed.it27@jecrc.ac.in");

        assertThat(postLogin(body, "not-an-ip").statusCode()).isEqualTo(401);
        assertThat(postLogin(body, "999.999.999.999").statusCode()).isEqualTo(401);
        assertThat(postLogin(body, "evil.example.com").statusCode()).isEqualTo(401);
        // Fourth malformed non-IP value normalizes to "unknown" and is rate-limited
        assertThat(postLogin(body, "bad-host").statusCode()).isEqualTo(429);
        // Empty/whitespace hops are ignored by RemoteIpValve and safely fall back to peer IP
        assertThat(postLogin(body, " , ").statusCode()).isEqualTo(401);
    }

    @Test
    void trustedProxy_httpsProtocolHeader_setsSecureStateCookie() throws Exception {
        HttpResponse<String> response = getAuthorize("https");
        assertThat(response.statusCode()).isEqualTo(302);

        List<String> setCookies = response.headers().allValues(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).anySatisfy(cookie -> {
            assertThat(cookie).contains("pms_oauth_state=");
            assertThat(cookie).contains("; Secure");
        });
    }

    @Test
    void trustedProxy_httpProtocolHeader_doesNotSetSecureStateCookie() throws Exception {
        HttpResponse<String> response = getAuthorize("http");
        assertThat(response.statusCode()).isEqualTo(302);

        List<String> setCookies = response.headers().allValues(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).anySatisfy(cookie -> {
            assertThat(cookie).contains("pms_oauth_state=");
            assertThat(cookie).doesNotContain("; Secure");
        });
    }

    private String loginPayload(String email) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword("WrongPass123!");
        return objectMapper.writeValueAsString(req);
    }

    private HttpResponse<String> postLogin(String body, String forwardedFor) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/login"))
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .header("X-Forwarded-For", forwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getAuthorize(String forwardedProto) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/oauth2/google/authorize?portal=STUDENT"))
                .header("X-Forwarded-Proto", forwardedProto)
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
