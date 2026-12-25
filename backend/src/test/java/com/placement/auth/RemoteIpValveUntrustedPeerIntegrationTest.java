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
 * Verifies embedded Tomcat RemoteIpValve rejects X-Forwarded-* headers from untrusted peers
 * using the production internal-proxies configuration (172.28.0.2).
 */
@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.forward-headers-strategy=native",
                "server.tomcat.remoteip.remote-ip-header=X-Forwarded-For",
                "server.tomcat.remoteip.protocol-header=X-Forwarded-Proto",
                "server.tomcat.remoteip.protocol-header-https-value=https",
                "server.tomcat.remoteip.internal-proxies=172\\.28\\.0\\.2",
                "app.auth.rate-limit.enabled=true",
                "app.auth.rate-limit.trust-forwarded-headers=false",
                "app.auth.rate-limit.login.max-attempts=3",
                "app.auth.rate-limit.login.window-seconds=60",
                "app.auth.rate-limit.login-ip.max-attempts=3",
                "app.auth.rate-limit.login-ip.window-seconds=60",
                "app.auth.google.enabled=true",
                "app.auth.google.client-id=test-client-id",
                "app.auth.google.client-secret=test-client-secret",
                "spring.datasource.url=jdbc:h2:mem:remoteip_untrusted_it;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
        }
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RemoteIpValveUntrustedPeerIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Test
    void untrustedPeer_cannotSpoofClientIpWithXForwardedFor() throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail("untrusted.it27@jecrc.ac.in");
        req.setPassword("WrongPass123!");
        String body = objectMapper.writeValueAsString(req);

        for (int i = 1; i <= 3; i++) {
            HttpResponse<String> response = postLogin(body, "198.51.100." + i);
            assertThat(response.statusCode()).isEqualTo(401);
        }

        // Rotating X-Forwarded-For from an untrusted peer (127.0.0.1) still hits the same bucket
        HttpResponse<String> blocked = postLogin(body, "198.51.100.99");
        assertThat(blocked.statusCode()).isEqualTo(429);
    }

    @Test
    void untrustedPeer_cannotManipulateIsSecureWithXForwardedProto() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/oauth2/google/authorize?portal=STUDENT"))
                .header("X-Forwarded-Proto", "https")
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(302);

        List<String> setCookies = response.headers().allValues(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).anySatisfy(cookie -> {
            assertThat(cookie).contains("pms_oauth_state=");
            assertThat(cookie).doesNotContain("; Secure");
        });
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
}
